"""Operator-only web API. No public registration or client-supplied privileges."""
import hashlib, hmac, json, secrets, time, threading, os
from pathlib import Path
from http.cookies import SimpleCookie
from urllib.parse import urlsplit, parse_qs
import phone_directory as phone
import idea_threads

COOKIE='__Host-vw_admin'
SCHEMA='''CREATE TABLE IF NOT EXISTS admin_audit(id INTEGER PRIMARY KEY,at INTEGER,operator TEXT,action TEXT,room TEXT,detail TEXT);
CREATE TABLE IF NOT EXISTS admin_attempts(ip TEXT,at INTEGER);
CREATE INDEX IF NOT EXISTS admin_attempts_at ON admin_attempts(at);'''

def set_credentials(path,user,password,origin):
    if not 1<=len(user)<=64 or len(password)<16:raise ValueError('Username required; password needs at least 16 characters')
    u=urlsplit(origin)
    if u.scheme!='https' or not u.netloc or u.path not in ('','/'):raise ValueError('HTTPS origin required')
    salt=secrets.token_bytes(16)
    data=dict(user=user,salt=salt.hex(),hash=hashlib.scrypt(password.encode(),salt=salt,n=16384,r=8,p=1).hex(),origin=origin.rstrip('/'))
    path=Path(path);tmp=path.with_suffix('.tmp')
    fd=os.open(tmp,os.O_WRONLY|os.O_CREAT|os.O_TRUNC,0o600)
    with os.fdopen(fd,'w') as f:json.dump(data,f)
    os.chmod(tmp,0o600);os.replace(tmp,path)

class Admin:
    def __init__(self,relay,config=None):
        self.relay=relay;self.config=Path(config) if config else Path(relay.path).parent/'admin.json'
        self.sessions={};self.lock=threading.RLock()
        with relay.db() as db:db.executescript(SCHEMA)
    def audit(self,user,action,room='',detail=''):
        with self.relay.db() as db:db.execute('INSERT INTO admin_audit(at,operator,action,room,detail) VALUES(?,?,?,?,?)',(int(time.time()),user,action,room,detail[:256]))
    def reply(self,h,status,data,cookie=None,mime='application/json; charset=utf-8'):
        body=data if isinstance(data,bytes) else json.dumps(data,ensure_ascii=False).encode()
        h.send_response(status)
        for k,v in {'Content-Type':mime,'Content-Length':str(len(body)),'Cache-Control':'no-store','X-Content-Type-Options':'nosniff','Referrer-Policy':'no-referrer','X-Frame-Options':'DENY','Cross-Origin-Resource-Policy':'same-origin','Permissions-Policy':'camera=(), microphone=(), geolocation=()','Content-Security-Policy':"default-src 'none'; script-src 'self'; style-src 'self'; connect-src 'self'; img-src 'self'; base-uri 'none'; frame-ancestors 'none'; form-action 'self'"}.items():h.send_header(k,v)
        if cookie:h.send_header('Set-Cookie',cookie)
        h.end_headers();h.wfile.write(body)
    def handle(self,h):
        path=urlsplit(h.path).path;params=parse_qs(urlsplit(h.path).query)
        if h.command=='GET' and path in ('/admin','/admin/','/admin/app.js','/admin/style.css'):
            name={'/admin/app.js':('app.js','application/javascript'),'/admin/style.css':('style.css','text/css')}.get(path,('index.html','text/html'))
            return self.reply(h,200,(Path(__file__).parent/'web'/name[0]).read_bytes(),mime=name[1]+'; charset=utf-8')
        try:config=json.loads(self.config.read_text())
        except (OSError,ValueError):return self.reply(h,503,{'error':'Панель ещё не настроена оператором'})
        if h.headers.get('Sec-Fetch-Site')=='cross-site':return self.reply(h,403,{'error':'Cross-site request rejected'})
        data={}
        if h.command=='POST':
            if h.headers.get('Origin')!=config['origin']:return self.reply(h,403,{'error':'Origin rejected'})
            size=int(h.headers.get('Content-Length','0'))
            if not 0<size<=65536 or h.headers.get_content_type()!='application/json':return self.reply(h,400,{'error':'JSON required; maximum 64 KB'})
            data=json.loads(h.rfile.read(size))
            if not isinstance(data,dict):raise ValueError('Object required')
        now=time.time()
        if path=='/admin/api/login' and h.command=='POST':
            ip=h.headers.get('X-Real-IP',h.client_address[0])[:128]
            # The service binds loopback; nginx overwrites X-Real-IP.
            with self.lock:
                with self.relay.db() as db:
                    db.execute('DELETE FROM admin_attempts WHERE at<?',(int(now)-600,))
                    count=db.execute('SELECT count(*) FROM admin_attempts WHERE ip=?',(ip,)).fetchone()[0]
                    total=db.execute('SELECT count(*) FROM admin_attempts').fetchone()[0]
                    if count>=6 or total>=100:return self.reply(h,429,{'error':'Слишком много попыток. Повтори через 10 минут.'})
                    db.execute('INSERT INTO admin_attempts VALUES(?,?)',(ip,int(now)))
                password=str(data.get('password',''))
                valid=len(password)<=256 and hmac.compare_digest(hashlib.scrypt(password.encode(),salt=bytes.fromhex(config['salt']),n=16384,r=8,p=1).hex(),config['hash'])
                if not valid or not hmac.compare_digest(str(data.get('user','')),config['user']):
                    self.audit('unknown','login_failed');return self.reply(h,401,{'error':'Неверный логин или пароль'})
                token=secrets.token_urlsafe(32);csrf=secrets.token_urlsafe(32)
                self.sessions={k:v for k,v in self.sessions.items() if v['expires']>now}
                if len(self.sessions)>=32:self.sessions.pop(next(iter(self.sessions)))
                self.sessions[hashlib.sha256(token.encode()).hexdigest()]=dict(user=config['user'],csrf=csrf,expires=now+3600,fingerprint=config['hash'])
                self.audit(config['user'],'login')
                return self.reply(h,200,dict(csrf=csrf,user=config['user']),f'{COOKIE}={token}; Path=/; Secure; HttpOnly; SameSite=Strict; Max-Age=3600')
        cookie=SimpleCookie();cookie.load(h.headers.get('Cookie',''));token=cookie.get(COOKIE)
        key=hashlib.sha256((token.value if token else '').encode()).hexdigest()
        with self.lock:session=self.sessions.get(key)
        if not session or session['expires']<=now or session['fingerprint']!=config['hash']:return self.reply(h,401,{'error':'Войди в панель'})
        if h.command=='POST' and not hmac.compare_digest(h.headers.get('X-CSRF-Token',''),session['csrf']):return self.reply(h,403,{'error':'CSRF rejected'})
        user=session['user'];op=path.removeprefix('/admin/api/')
        if op=='session' and h.command=='GET':return self.reply(h,200,dict(csrf=session['csrf'],user=user))
        if op=='logout' and h.command=='POST':
            with self.lock:self.sessions.pop(key,None)
            self.audit(user,'logout');return self.reply(h,200,{'ok':True},f'{COOKIE}=; Path=/; Secure; HttpOnly; SameSite=Strict; Max-Age=0')
        allowed = {'GET': ('rooms', 'players', 'phone', 'ideas', 'idea_thread', 'audit', 'rules'),
                   'POST': ('phone', 'contacts', 'rules', 'idea_thread')}
        if op not in allowed.get(h.command, ()):
            return self.reply(h,404,{'error':'Not found'})
        from server import room_name
        room=room_name(data.get('room',params.get('room',['play.neft.games'])[0]))
        with self.relay.db() as db:
            if op=='rooms' and h.command=='GET':
                rows=[r[0] for r in db.execute('SELECT room FROM users UNION SELECT room FROM ideas ORDER BY room')]
                return self.reply(h,200,dict(rooms=rows))
            if op in ('ideas', 'idea_thread'):
                try:
                    before = params.get('before', [None])[0]
                    if op == 'ideas':
                        result = idea_threads.list_topics(db, before, room if 'room' in params else None)
                    else:
                        topic = idea_threads.number(data.get('topic') if h.command == 'POST' else params.get('topic', [None])[0])
                        if h.command == 'POST':
                            db.execute('BEGIN IMMEDIATE')
                            source, sent = idea_threads.reply(db, topic, data, int(now))
                            if sent:
                                db.execute('INSERT INTO admin_audit(at,operator,action,room,detail) VALUES(?,?,?,?,?)',
                                           (int(now), user, 'idea_reply', source, str(topic)))
                        result = idea_threads.read_topic(db, topic, before)
                        db.commit()
                    return self.reply(h,200,result)
                except idea_threads.IdeaError as error:
                    db.rollback()
                    return self.reply(h,error.status,{'error':str(error)})
            if op=='phone' and h.command=='GET':
                return self.reply(h,200,phone.admin_view(db,room))
            if op=='phone' and h.command=='POST':
                try:
                    db.execute('BEGIN IMMEDIATE')
                    action = data.get('action')
                    if action == 'player':
                        account = phone.account_for_nick(db, room, data.get('nick'))
                        detail = phone.admin_update(db, room, dict(data, account=account))
                    elif action == 'organization':
                        leader = phone.account_for_nick(db, room, data.get('leader'))
                        detail = phone.admin_update(db, room, dict(data, leader=leader))
                    else:
                        raise phone.PhoneError('Неизвестное действие')
                    db.execute('INSERT INTO admin_audit(at,operator,action,room,detail) VALUES(?,?,?,?,?)',
                               (int(now),user,'phone_'+data['action'],room,detail))
                    db.commit()
                except phone.PhoneError as error:
                    db.rollback()
                    return self.reply(h,400,{'error':str(error)})
                result = {'ok': True}
                if action == 'organization':
                    result['id'] = detail
                return self.reply(h,200,result)
            if op=='players' and h.command=='GET':
                offset=max(0,min(9223372036854775807,int(params.get('offset',['0'])[0])))
                global_view=params.get('scope',[''])[0]=='global'
                search=params.get('q',[''])[0].strip()[:80]
                if global_view:
                    rows=db.execute('''WITH directory AS (
                        SELECT room,nick,seen,mod_version,1 AS current FROM users
                        UNION ALL
                        SELECT h.room,h.nick,h.seen,h.mod_version,0 FROM player_addresses h
                        JOIN users u ON u.room=h.room AND u.account=h.account
                        WHERE h.nick<>u.nick
                    ), ranked AS (
                        SELECT room,nick,seen,mod_version,current,
                            row_number() OVER (PARTITION BY room,nick ORDER BY current DESC,seen DESC,mod_version) AS rank
                        FROM directory WHERE instr(lower(nick),lower(:q))>0
                    )
                    SELECT room,nick,seen,mod_version,current FROM ranked WHERE rank=1
                    ORDER BY seen DESC,room,nick LIMIT 101 OFFSET :offset''',
                    dict(q=search,offset=offset)).fetchall()
                else:
                    rows=db.execute('''SELECT room,nick,seen,mod_version,1 AS current FROM users WHERE room=?
                        ORDER BY seen DESC,nick,account LIMIT 101 OFFSET ?''',(room,offset)).fetchall()
                rooms=[r[0] for r in db.execute('SELECT DISTINCT room FROM users ORDER BY room LIMIT 500')]
                self.audit(user,'players','*' if global_view else room)
                return self.reply(h,200,dict(rows=[dict(r) for r in rows[:100]],rooms=rooms,
                                            now=int(now),offset=offset,hasMore=len(rows)>100))
            if op=='contacts' and h.command=='POST':
                db.execute('BEGIN IMMEDIATE')
                try:
                    sender = phone.account_for_nick(db, room, data.get('sender'))
                    target = phone.account_for_nick(db, room, data.get('target'))
                except phone.PhoneError as error:
                    return self.reply(h,400,{'error':str(error)})
                mode = data.get('mode')
                if sender == target or mode not in ('request', 'add'):
                    return self.reply(h,400,{'error':'Выберите двух разных игроков одного сервера'})
                if mode=='add':
                    db.executemany('INSERT OR IGNORE INTO contacts VALUES (?,?,?)',
                                  [(room,sender,target),(room,target,sender)])
                    db.execute('DELETE FROM contact_requests WHERE room=? AND ((sender=? AND target=?) OR (sender=? AND target=?))',
                               (room,sender,target,target,sender))
                elif not db.execute('SELECT 1 FROM contacts WHERE room=? AND account=? AND peer=?',
                                    (room,sender,target)).fetchone():
                    db.execute("""INSERT INTO contact_requests VALUES(?,?,?,?,'pending')
                                  ON CONFLICT(room,sender,target) DO UPDATE SET at=excluded.at,state='pending'""",
                               (room,sender,target,int(now)))
                db.execute('INSERT INTO admin_audit(at,operator,action,room,detail) VALUES(?,?,?,?,?)',
                           (int(now),user,'contacts_'+mode,room,sender+' → '+target))
                db.commit()
                return self.reply(h,200,{'ok':True})
            if op=='audit' and h.command=='GET':
                rows = db.execute('''SELECT at,operator,action,room FROM admin_audit
                    WHERE action NOT IN ('messages','groups','photo','smoke') ORDER BY id DESC LIMIT 100''')
                return self.reply(h,200,dict(rows=[dict(row) for row in rows]))
        if op=='rules':
            if h.command=='GET':return self.reply(h,200,dict(rules=self.relay.recovery_rules(room)))
            if h.command=='POST':
                rules=data.get('rules')
                if not isinstance(rules,list) or len(rules)>64 or not all(isinstance(v,str) and 0<len(v)<=4096 and v.strip().startswith('{') and v.strip().endswith('}') and v.strip()!='{}' for v in rules):raise ValueError('Нужен список до 64 непустых SNBT-шаблонов')
                with self.lock:
                    path=self.relay.recovery_rules_path
                    try:all_rules=json.loads(path.read_text())
                    except FileNotFoundError:all_rules={}
                    all_rules[room]=rules
                    raw=json.dumps(all_rules,ensure_ascii=False,indent=2)
                    if len(raw.encode())>262144:raise ValueError('Список слишком большой')
                    temp=path.with_suffix('.tmp');fd=os.open(temp,os.O_WRONLY|os.O_CREAT|os.O_TRUNC,0o600)
                    with os.fdopen(fd,'w') as f:f.write(raw)
                    os.replace(temp,path)
                self.audit(user,'rules',room,str(len(rules)));return self.reply(h,200,{'ok':True})
        return self.reply(h,404,{'error':'Not found'})
