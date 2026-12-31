"""Stored MAX video attachments shared with the message's recipients."""
import base64
import re
import struct


CONTENT_TYPE = "application/vnd.turbomobile.video+json"
MAX_BYTES = 480_000
MAX_ENVELOPE = 900_000
PREFIX = "[vw-video:1]"
CLIP_ID = re.compile(r"[a-f0-9]{32}")
ACCOUNT = re.compile(r"[a-f0-9]{64}")
STORAGE_LIMIT = 256 * 1024 * 1024
PLAYER_LIMIT = 24 * 1024 * 1024
RETENTION = 30 * 24 * 60 * 60

SCHEMA = """
CREATE TABLE IF NOT EXISTS video_attachments(
    id TEXT NOT NULL, room TEXT NOT NULL, sender TEXT NOT NULL, target TEXT NOT NULL,
    seconds INTEGER NOT NULL, contents BLOB NOT NULL, at INTEGER NOT NULL,
    PRIMARY KEY(room,sender,id)
);
CREATE INDEX IF NOT EXISTS video_attachments_expiry ON video_attachments(at);
"""


def handle(db, room, account, now, request, validate_target):
    clip = request.get("id")
    if not isinstance(clip, str) or not CLIP_ID.fullmatch(clip):
        raise ValueError("Некорректный номер видео")
    if request["op"] == "video_get":
        sender = request.get("sender")
        if not isinstance(sender, str) or not ACCOUNT.fullmatch(sender):
            raise ValueError("Некорректный отправитель")
        row = db.execute("""SELECT v.contents FROM video_attachments v
            WHERE v.room=? AND v.sender=? AND v.id=? AND v.at>=?
            AND (v.sender=? OR v.target=? OR EXISTS (SELECT 1 FROM members
                WHERE group_id=v.target AND account=?))""",
            (room, sender, clip, now-RETENTION, account, account, account)).fetchone()
        if row is None:
            raise ValueError("Видео недоступно или срок хранения истёк")
        return {"video": base64.b64encode(row[0]).decode("ascii")}

    target = request.get("target")
    validate_target(db, room, account, target)
    previous = db.execute("SELECT target FROM video_attachments WHERE room=? AND sender=? AND id=?",
                          (room, account, clip)).fetchone()
    if previous is not None:
        if previous[0] != target:
            raise ValueError("Видео уже отправлено в другой чат")
        return {"video": clip}
    encoded = request.get("video")
    if not isinstance(encoded, str) or len(encoded) > MAX_BYTES * 4 // 3:
        raise ValueError("Видео слишком большое")
    try:
        data = base64.b64decode(encoded, validate=True)
    except ValueError as error:
        raise ValueError("Не удалось прочитать видео") from error
    seconds = validate_clip(data)
    db.execute("DELETE FROM video_attachments WHERE at<?", (now-RETENTION,))
    if db.execute("SELECT count(*) FROM video_attachments WHERE sender=? AND at>?",
                  (account, now-60)).fetchone()[0] >= 6:
        raise ValueError("Слишком много видео за минуту")
    stored = db.execute("SELECT sum(length(contents)), sum(CASE WHEN sender=? THEN length(contents) ELSE 0 END) "
                        "FROM video_attachments", (account,)).fetchone()
    if (stored[0] or 0) + len(data) > STORAGE_LIMIT or (stored[1] or 0) + len(data) > PLAYER_LIMIT:
        raise ValueError("Хранилище видео заполнено")
    db.execute("INSERT INTO video_attachments VALUES(?,?,?,?,?,?,?)", (clip, room, account, target, seconds, data, now))
    db.execute("INSERT INTO messages(room,sender,target,body,at) VALUES (?,?,?,?,?)",
               (room, account, target, f"{PREFIX}{clip}:{seconds}", now))
    return {"video": clip}


def chunk_end(data, offset, limit):
    if offset + 8 > limit:
        raise ValueError("Некорректное видео")
    length, = struct.unpack_from("<I", data, offset + 4)
    end = offset + 8 + length + (length & 1)
    if end > limit:
        raise ValueError("Некорректное видео")
    return length, end


def validate_clip(data):
    # These are the MJPEG AVI files the phone writes. Keep the relay independent of video codecs.
    if (not 88 <= len(data) <= MAX_BYTES or data[:4] != b"RIFF" or data[8:12] != b"AVI "
            or data[12:16] != b"LIST" or data[20:32] != b"hdrlavih8\0\0\0"):
        raise ValueError("Некорректное видео")
    size, = struct.unpack_from("<I", data, 4)
    frame_time, _, _, _, frames, _, streams, _, width, height = struct.unpack_from("<10I", data, 32)
    seconds = (frame_time * frames + 999_999) // 1_000_000
    if (size != len(data)-8 or not 1 <= seconds <= 60 or frame_time not in (100_000, 200_000, 250_000)
            or frames < 1 or streams != 1 or not 1 <= width <= 384 or not 1 <= height <= 384):
        raise ValueError("Некорректное видео")
    header_len, movie = chunk_end(data, 12, len(data))
    movie_len, end = chunk_end(data, movie, len(data))
    if (header_len < 68 or movie_len < 4 or data[movie:movie+4] != b"LIST"
            or data[movie+8:movie+12] != b"movi"):
        raise ValueError("Некорректное видео")
    offset = movie + 12
    for _ in range(frames):
        length, next_frame = chunk_end(data, offset, end)
        if (length < 4 or data[offset:offset+4] != b"00dc" or data[offset+8:offset+10] != b"\xff\xd8"
                or data[offset+6+length:offset+8+length] != b"\xff\xd9"):
            raise ValueError("Некорректное видео")
        offset = next_frame
    if offset != end:
        raise ValueError("Некорректное видео")
    return seconds
