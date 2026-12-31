"""Discussions which belong to the signed account that submitted the idea."""
import re

SCHEMA = """
CREATE TABLE IF NOT EXISTS idea_topics(
    id INTEGER PRIMARY KEY,
    room TEXT NOT NULL, account TEXT NOT NULL, request_id TEXT NOT NULL,
    UNIQUE(room, account, request_id)
);
CREATE INDEX IF NOT EXISTS idea_topics_owner ON idea_topics(account, id DESC);
CREATE TABLE IF NOT EXISTS idea_replies(
    id INTEGER PRIMARY KEY,
    topic INTEGER NOT NULL REFERENCES idea_topics(id),
    role TEXT NOT NULL CHECK(role IN ('author', 'admin')),
    nonce TEXT NOT NULL, body TEXT NOT NULL, at INTEGER NOT NULL,
    UNIQUE(topic, role, nonce)
);
CREATE INDEX IF NOT EXISTS idea_replies_recent ON idea_replies(topic, id DESC);
"""

TOPICS = """
    SELECT t.id, t.room, i.nick, i.body, i.at,
           (SELECT COUNT(*) FROM idea_replies WHERE topic=t.id) AS replyCount
    FROM idea_topics t JOIN ideas i USING(room, account, request_id)
"""
TOPIC_PAGE = 30
REPLY_PAGE = 30
MAX_ID = 2**63 - 1


class IdeaError(ValueError):
    def __init__(self, message, status=400):
        super().__init__(message)
        self.status = status


def backfill(db):
    db.execute("""INSERT OR IGNORE INTO idea_topics(room, account, request_id)
                  SELECT room, account, request_id FROM ideas ORDER BY at, room, account, request_id""")


def ensure_topic(db, room, account, request_id):
    db.execute("INSERT OR IGNORE INTO idea_topics(room, account, request_id) VALUES(?, ?, ?)",
               (room, account, request_id))


def number(value, default=None):
    if value is None and default is not None:
        return default
    if isinstance(value, str) and re.fullmatch(r"[1-9][0-9]{0,18}", value):
        value = int(value)
    if type(value) is not int or not 1 <= value <= MAX_ID:
        raise IdeaError("Некорректный номер")
    return value


def list_topics(db, before=None, room=None, account=None):
    rows = db.execute(TOPICS + """
        WHERE t.id < ? AND (? IS NULL OR t.room=?) AND (? IS NULL OR t.account=?)
        ORDER BY t.id DESC LIMIT ?
    """, (number(before, MAX_ID), room, room, account, account, TOPIC_PAGE + 1)).fetchall()
    return page(rows, TOPIC_PAGE)


def page(rows, size):
    visible = rows[:size]
    return dict(rows=[dict(row) for row in visible], nextBefore=visible[-1]["id"] if len(rows) > size else None)


def read_topic(db, topic, before=None, account=None):
    topic = number(topic)
    row = db.execute(TOPICS + "WHERE t.id=? AND (? IS NULL OR t.account=?)", (topic, account, account)).fetchone()
    if row is None:
        raise IdeaError("Идея не найдена", 404)
    replies = db.execute("""SELECT id, role, body, at FROM idea_replies WHERE topic=? AND id<?
                            ORDER BY id DESC LIMIT ?""",
                         (topic, number(before, MAX_ID), REPLY_PAGE + 1)).fetchall()
    history = page(replies, REPLY_PAGE)
    return dict(topic=dict(row), replies=history["rows"][::-1], nextBefore=history["nextBefore"])


def reply(db, topic, request, now, account=None):
    nonce, body = request.get("id"), request.get("body")
    if not isinstance(nonce, str) or not re.fullmatch(r"[0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12}", nonce):
        raise IdeaError("Некорректный номер ответа")
    if not isinstance(body, str) or not 1 <= len(body.strip()) <= 500:
        raise IdeaError("Ответ должен содержать от 1 до 500 символов")
    ownership = db.execute("SELECT room FROM idea_topics WHERE id=? AND (? IS NULL OR account=?)",
                           (topic, account, account)).fetchone()
    if ownership is None:
        raise IdeaError("Идея не найдена", 404)
    room = ownership["room"]
    role = "admin" if account is None else "author"
    if db.execute("SELECT 1 FROM idea_replies WHERE topic=? AND role=? AND nonce=?",
                  (topic, role, nonce)).fetchone():
        return room, False
    if account is not None and db.execute("""
        SELECT COUNT(*) FROM idea_replies r JOIN idea_topics t ON t.id=r.topic
        WHERE t.account=? AND r.role='author' AND r.at>?
    """, (account, now - 60)).fetchone()[0] >= 5:
        raise IdeaError("Подожди минуту перед следующим ответом", 429)
    db.execute("INSERT INTO idea_replies(topic, role, nonce, body, at) VALUES(?, ?, ?, ?, ?)",
               (topic, role, nonce, body.strip(), now))
    return room, True
