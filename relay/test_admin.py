import unittest,tempfile,subprocess,socket,time,json,http.client,sys,sqlite3,base64,uuid
from pathlib import Path
from cryptography.hazmat.primitives.asymmetric.ed25519 import Ed25519PrivateKey
from cryptography.hazmat.primitives.serialization import Encoding,PublicFormat
sys.path.insert(0,str(Path(__file__).parent))
from admin import set_credentials
ORIGIN='https://panel.example'
class AdminHttpTest(unittest.TestCase):
 @classmethod
 def setUpClass(cls):
  cls.temp=tempfile.TemporaryDirectory();cls.root=Path(cls.temp.name)
  set_credentials(cls.root/'admin.json','operator','test-password-long-enough',ORIGIN)
  with sqlite3.connect(cls.root/'db.sqlite3') as db:
   db.execute('CREATE TABLE users(room TEXT, account TEXT, nick TEXT, uuid TEXT, dimension TEXT, seen INTEGER, PRIMARY KEY(room,account))')
   db.execute('INSERT INTO users VALUES(?,?,?,?,?,?)',('versions.example','legacy','Legacy','uuid','overworld',0))
   db.execute('''CREATE TABLE ideas(room TEXT NOT NULL, account TEXT NOT NULL, request_id TEXT NOT NULL,
       nick TEXT NOT NULL, body TEXT NOT NULL, at INTEGER NOT NULL, PRIMARY KEY(room,account,request_id))''')
   db.execute('INSERT INTO ideas VALUES(?,?,?,?,?,?)',('legacy-ideas.example','legacy','old-receipt','Legacy','Older idea',1))
  with socket.socket() as s:s.bind(('127.0.0.1',0));cls.port=s.getsockname()[1]
  cls.proc=subprocess.Popen([sys.executable,str(Path(__file__).parent/'server.py'),'--port',str(cls.port),'--database',str(cls.root/'db.sqlite3')],stdout=subprocess.DEVNULL)
  for i in range(100):
   try:
    c=http.client.HTTPConnection('127.0.0.1',cls.port);c.request('GET','/admin/');c.getresponse().read();c.close();break
   except OSError:time.sleep(.05)
  else:raise RuntimeError('Server did not start')
 @classmethod
 def tearDownClass(cls):cls.proc.terminate();cls.proc.wait(timeout=5);cls.temp.cleanup()
 def req(self,path,data=None,cookie='',csrf='',origin=ORIGIN,ip='test'):
  c=http.client.HTTPConnection('127.0.0.1',self.port,timeout=5)
  headers={'Origin':origin,'Content-Type':'application/json','X-Real-IP':ip,'Cookie':cookie,'X-CSRF-Token':csrf}
  c.request('GET' if data is None else 'POST','/admin/'+path,None if data is None else json.dumps(data),headers)
  r=c.getresponse();body=r.read();headers=dict(r.getheaders());status=r.status;c.close()
  return status,headers,json.loads(body) if headers.get('Content-Type','').startswith('application/json') else body if headers.get('Content-Type','').startswith('image/') else body.decode()
 def login(self,ip='test'):
  status,h,r=self.req('api/login',{'user':'operator','password':'test-password-long-enough'},ip=ip)
  self.assertEqual(status,200);self.assertIn('Secure; HttpOnly; SameSite=Strict',h['Set-Cookie']);return h['Set-Cookie'].split(';')[0],r['csrf']
 def test_01_unauthorized(self):
  for op in ('players','messages','groups','audit','rules','session','rooms','photo','phone','ideas','idea_thread?topic=1'):
   self.assertEqual(self.req('api/'+op)[0],401)
  self.assertEqual(self.req('api/smoke',{'room':'play.neft.games'})[0],401)
  status,h,body=self.req('');self.assertEqual(status,200);self.assertIn('no-store',h['Cache-Control']);self.assertIn("frame-ancestors 'none'",h['Content-Security-Policy'])
 def test_idea_inbox(self):
  room='ideas.example'
  key=Ed25519PrivateKey.generate()
  def send(payload_fields, sign=key, source=room):
   public=base64.b64encode(sign.public_key().public_bytes(Encoding.DER,PublicFormat.SubjectPublicKeyInfo)).decode()
   stamp=int(time.time());nonce=str(uuid.uuid4())
   payload=base64.b64encode(json.dumps(dict(room=source,nick='Tester',**payload_fields)).encode()).decode()
   signature=base64.b64encode(sign.sign(f'{stamp}\n{nonce}\n{payload}'.encode())).decode()
   client=http.client.HTTPConnection('127.0.0.1',self.port,timeout=5)
   try:
    client.request('POST','/api',json.dumps(dict(timestamp=stamp,nonce=nonce,key=public,payload=payload,signature=signature)),
                   {'Content-Type':'application/json'})
    response=client.getresponse()
    return response.status,json.loads(response.read())
   finally:
    client.close()
  def send_idea(request_id,body,source=room):
   return send(dict(op='idea',id=request_id,body=body),source=source)
  request_id=str(uuid.uuid4())
  self.assertEqual(send_idea(request_id,'  More sticker colors  ')[1]['idea'],{'id':request_id})
  self.assertEqual(send_idea(request_id,'Duplicate')[1]['idea'],{'id':request_id})
  self.assertIn('error',send_idea(str(uuid.uuid4()),'Another idea')[1]['idea'])
  self.assertEqual(send_idea(str(uuid.uuid4()),'x'*501)[0],400)
  self.assertEqual(send_idea(request_id,'Idea from second server','ideas-two.example')[0],200)
  cookie,csrf=self.login('ideas')
  self.assertIn('data-tab="ideas"',self.req('')[2])
  self.assertIn(room,self.req('api/rooms',cookie=cookie)[2]['rooms'])
  status,_,inbox=self.req('api/ideas?room='+room,cookie=cookie)
  self.assertEqual(status,200)
  self.assertEqual([(row['nick'],row['body']) for row in inbox['rows']],[('Tester','More sticker colors')])
  self.assertEqual(self.req('api/ideas?room=other.example',cookie=cookie)[2]['rows'],[])
  global_inbox=self.req('api/ideas',cookie=cookie)[2]['rows']
  self.assertEqual({row['room'] for row in global_inbox},{room,'ideas-two.example','legacy-ideas.example'})
  self.assertEqual(len({row['id'] for row in global_inbox}),3)
  topic=inbox['rows'][0]['id'];path='api/idea_thread?topic='+str(topic)
  body=dict(topic=topic,id=str(uuid.uuid4()),body='Thanks <tester>!')
  self.assertEqual(self.req('api/idea_thread',body)[0],401)
  self.assertEqual(self.req('api/idea_thread',body,cookie=cookie)[0],403)
  self.assertEqual(self.req('api/idea_thread',body,cookie=cookie,csrf=csrf,origin='https://other.example')[0],403)
  self.assertEqual(self.req('api/idea_thread',dict(body,body='  '),cookie=cookie,csrf=csrf)[0],400)
  for _ in range(2):
   result=self.req('api/idea_thread',body,cookie=cookie,csrf=csrf)
   self.assertEqual(result[0],200)
   self.assertEqual([(row['role'],row['body']) for row in result[2]['replies']],[('admin','Thanks <tester>!')])
  mine=send(dict(op='idea_threads'),source='current.example')[1]['idea']['rows']
  self.assertEqual({row['room'] for row in mine},{room,'ideas-two.example'})
  self.assertTrue(all(set(row)=={'id','room','nick','body','at','replyCount'} for row in mine))
  stranger=Ed25519PrivateKey.generate()
  self.assertEqual(send(dict(op='idea_threads'),stranger)[1]['idea']['rows'],[])
  self.assertIn('error',send(dict(op='idea_thread',topic=topic),stranger)[1]['idea'])
  self.assertIn('error',send(dict(op='idea_reply',**body),stranger)[1]['idea'])
  reply=dict(topic=topic,id=str(uuid.uuid4()),body='An answer from the player')
  for _ in range(2):
   own=send(dict(op='idea_reply',**reply),source='current.example')[1]['idea']
   self.assertEqual([row['role'] for row in own['replies']],['admin','author'])
  self.assertEqual(self.req(path,cookie=cookie)[2]['replies'][-1]['body'],reply['body'])
  self.assertEqual(self.req('api/idea_thread?topic=0',cookie=cookie)[0],400)
  self.assertEqual(len([v for v in self.req('api/audit',cookie=cookie)[2]['rows'] if v['action']=='idea_reply']),1)
 def test_02_origin_csrf_logout(self):
  self.assertEqual(self.req('api/login',{},origin='https://evil.example')[0],403)
  cookie,csrf=self.login('csrf')
  self.assertEqual(self.req('api/rules',{'rules':[]},cookie=cookie)[0],403)
  self.assertEqual(self.req('api/rules',{'rules':[]},cookie=cookie,csrf=csrf,origin='https://evil.example')[0],403)
  self.assertEqual(self.req('api/logout',{},cookie,csrf)[0],200)
  self.assertEqual(self.req('api/players',cookie=cookie)[0],401)
 def test_03_rules_reload_and_rooms(self):
  cookie,csrf=self.login('rules')
  rules=['{medical:1b}','{medical:2b}']
  self.assertEqual(self.req('api/rules',{'room':'play.neft.games','rules':rules},cookie,csrf)[0],200)
  self.assertEqual(self.req('api/rules?room=play.neft.games',cookie=cookie)[2]['rules'],rules)
  self.assertEqual(self.req('api/rules?room=other.example',cookie=cookie)[2]['rules'],[])
  self.assertEqual(self.req('api/rules',{'rules':['{}']},cookie,csrf)[0],400)
  self.assertEqual(self.req('api/rules',{'rules':[]},cookie,csrf)[0],200)
 def test_private_data_stays_in_sqlite(self):
  room = 'private.example'
  account = 'account-alice-fixture'
  identifier = str(uuid.uuid4())
  ip = '198.51.100.91'
  message = 'Private message fixture'
  attachment = '[vw-photo:1]' + 'a' * 64 + ':0:1:Zml4dHVyZQ=='
  now = int(time.time())
  with sqlite3.connect(self.root/'db.sqlite3') as db:
   db.execute('INSERT INTO users(room,account,nick,uuid,dimension,seen,ip) VALUES(?,?,?,?,?,?,?)',
              (room,account,'Alice',identifier,'overworld',now,ip))
   db.execute('INSERT INTO groups_(id,room,name,owner) VALUES(?,?,?,?)',('private-group',room,'Private group fixture',account))
   db.executemany('INSERT INTO messages(room,sender,target,body,at) VALUES(?,?,?,?,?)',
                  [(room,account,'bob',body,now) for body in (message,attachment)])
   db.executemany('INSERT INTO admin_audit(at,operator,action,room,detail) VALUES(?,?,?,?,?)',
                  [(now,'operator',action,room,detail) for action,detail in
                   [('messages',account),('groups','private-group'),('photo',attachment),
                    ('smoke',identifier),('phone_player',account),('players',ip)]])
   before = db.execute('SELECT count(*) FROM events').fetchone()[0]

  cookie,csrf = self.login('private')
  for op in ('messages', 'groups', 'photo'):
   status,_,body = self.req(f'api/{op}?room={room}',cookie=cookie)
   self.assertEqual((status,body),(404,{'error':'Not found'}))
  smoke = dict(room=room,account=account,shape='heart',color='#ff3388',duration=3,scale=1)
  self.assertEqual(self.req('api/smoke',smoke,cookie,csrf)[0],404)
  for op in ('players?room='+room,'players?scope=global','phone?room='+room,'audit'):
   status,_,body = self.req('api/'+op,cookie=cookie)
   self.assertEqual(status,200)
   raw = json.dumps(body)
   for hidden in (account,identifier,ip,message,attachment,'Private group fixture','"account"','"uuid"','"ip"','"detail"'):
    self.assertNotIn(hidden,raw)
  actions = {row['action'] for row in self.req('api/audit',cookie=cookie)[2]['rows']}
  self.assertTrue({'phone_player','players'} <= actions)
  self.assertFalse(actions.intersection(('messages','groups','photo','smoke')))
  page = self.req('')[2]
  script = self.req('app.js')[2]
  for hidden in ('Переписки MAX','Студия дыма','>ID<','>IP<','player.account','player.ip','/admin/api/photo'):
   self.assertNotIn(hidden,page+script)

  with sqlite3.connect(self.root/'db.sqlite3') as db:
   self.assertEqual(db.execute('SELECT account,uuid,ip FROM users WHERE room=?',(room,)).fetchone(),
                    (account,identifier,ip))
   self.assertEqual([row[0] for row in db.execute('SELECT body FROM messages WHERE room=? ORDER BY id',(room,))],
                    [message,attachment])
   self.assertEqual(db.execute('SELECT owner FROM groups_ WHERE room=?',(room,)).fetchone(),(account,))
   self.assertEqual(db.execute('SELECT detail FROM admin_audit WHERE room=? AND action=?',(room,'smoke')).fetchone(),
                    (identifier,))
   self.assertEqual(db.execute('SELECT count(*) FROM events').fetchone()[0],before)

 def test_05_rate_limit(self):
  for i in range(6):self.assertEqual(self.req('api/login',{'user':'operator','password':'wrong'},ip='bruteforce')[0],401)
  self.assertEqual(self.req('api/login',{'user':'operator','password':'test-password-long-enough'},ip='bruteforce')[0],429)
 def test_phone_directory_operator_permissions(self):
  room = 'phone-panel.example'
  with sqlite3.connect(self.root/'db.sqlite3') as db:
   db.executemany('INSERT INTO users(room,account,nick,uuid,dimension,seen) VALUES(?,?,?,?,?,?)',
                  [(room, account, nick, str(uuid.uuid4()), 'overworld', 0)
                   for account, nick in [('alice','Alice'), ('bob','Bob')]])
  cookie, csrf = self.login('phone-panel')
  player = dict(room=room, action='player', nick='aLiCe', number='009-Ж')
  self.assertEqual(self.req('api/phone', player, cookie)[0], 403)
  self.assertEqual(self.req('api/phone', player, cookie, csrf)[2], {'ok': True})
  self.assertEqual(self.req('api/phone', dict(player, nick='', account='alice'), cookie, csrf)[0], 400)
  organization = dict(room=room, action='organization', leader='bob', name='Служба', number='009-Ж')
  self.assertEqual(self.req('api/phone', organization, cookie, csrf)[0], 400)
  organization['number'] = 'Пожарные #1'
  self.assertEqual(self.req('api/phone', organization, cookie, csrf)[0], 200)
  status, _, data = self.req('api/phone?room='+room, cookie=cookie)
  self.assertEqual(status, 200)
  self.assertEqual(data['players'][0]['number'], '009-Ж')
  self.assertEqual(data['organizations'][0]['leaderNick'], 'Bob')
  self.assertNotIn('leader', data['organizations'][0])
 def test_player_mod_version(self):
  key=Ed25519PrivateKey.generate()
  public=base64.b64encode(key.public_key().public_bytes(Encoding.DER,PublicFormat.SubjectPublicKeyInfo)).decode()
  room='versions.example'
  cookie,_=self.login('versions')
  def versions():
   status,_,response=self.req('api/players?room='+room,cookie=cookie)
   self.assertEqual(status,200)
   return {row['nick']:row['mod_version'] for row in response['rows']}
  def sync(**fields):
   stamp=int(time.time());nonce=str(uuid.uuid4())
   payload=base64.b64encode(json.dumps(dict(room=room,nick='Updated',**fields)).encode()).decode()
   signature=base64.b64encode(key.sign(f'{stamp}\n{nonce}\n{payload}'.encode())).decode()
   data=dict(timestamp=stamp,nonce=nonce,key=public,payload=payload,signature=signature)
   client=http.client.HTTPConnection('127.0.0.1',self.port,timeout=5)
   try:
    client.request('POST','/api',json.dumps(data),{'Content-Type':'application/json'})
    response=client.getresponse()
    self.assertEqual(response.status,200)
    self.assertNotIn('mod_version',json.loads(response.read())['users'][0])
   finally:
    client.close()
  self.assertEqual(versions(),{'Legacy':None})
  sync(modVersion='2.2.25-client+mc26.3-author')
  self.assertEqual(versions(),{'Legacy':None,'Updated':'2.2.25-client+mc26.3-author'})
  sync(modVersion='2.2.25-client+mc1.21.11')
  self.assertEqual(versions()['Updated'],'2.2.25-client+mc1.21.11')
  sync()
  self.assertIsNone(versions()['Updated'])
 def test_global_player_search_by_nickname(self):
  key=Ed25519PrivateKey.generate()
  public=base64.b64encode(key.public_key().public_bytes(Encoding.DER,PublicFormat.SubjectPublicKeyInfo)).decode()
  def sync(room,nick,ip):
   stamp=int(time.time());nonce=str(uuid.uuid4())
   payload=base64.b64encode(json.dumps(dict(room=room,nick=nick,ip='198.51.100.200')).encode()).decode()
   signature=base64.b64encode(key.sign(f'{stamp}\n{nonce}\n{payload}'.encode())).decode()
   with_response=dict(timestamp=stamp,nonce=nonce,key=public,payload=payload,signature=signature)
   client=http.client.HTTPConnection('127.0.0.1',self.port,timeout=5)
   try:
    client.request('POST','/api',json.dumps(with_response),{'Content-Type':'application/json','X-Real-IP':ip})
    response=client.getresponse()
    self.assertEqual(response.status,200)
    self.assertNotIn('ip',json.loads(response.read())['users'][0])
   finally:
    client.close()
  sync('alpha.example','EarlierNick','2001:0db8::10')
  sync('alpha.example','EarlierNick','198.51.100.7')
  sync('alpha.example','LatestNick','198.51.100.10')
  sync('beta.example','AnotherNick','2001:db8::10')
  sync('beta.example','AnotherNick','2001:db8::10')
  sync('gamma.example','UnknownAddress','127.0.0.1, 198.51.100.3')
  cookie,_=self.login('player-addresses')
  def players(query):
   status,headers,response=self.req('api/players?'+query,cookie=cookie)
   self.assertEqual(status,200)
   self.assertEqual(headers['Cache-Control'],'no-store')
   return response['rows']
  self.assertEqual(self.req('api/players?scope=global')[0],401)
  self.assertEqual(players('scope=global&q=2001%3A0db8%3A%3A10'),[])
  found=players('scope=global&q=nick')
  self.assertEqual({(row['room'],row['nick'],row['current']) for row in found},
                   {('alpha.example','EarlierNick',0),('alpha.example','LatestNick',1),
                    ('beta.example','AnotherNick',1)})
  self.assertEqual(len(found),3)
  self.assertTrue(all(set(row)=={'room','nick','seen','mod_version','current'} for row in found))
  self.assertEqual([row['nick'] for row in players('room=alpha.example')],['LatestNick'])
  self.assertEqual([row['nick'] for row in players('scope=global&q=earlier')],['EarlierNick'])
  with sqlite3.connect(self.root/'db.sqlite3') as db:
   self.assertEqual(db.execute('SELECT ip FROM users WHERE room=?',('alpha.example',)).fetchone(),('198.51.100.10',))
   self.assertEqual({row[0] for row in db.execute('SELECT ip FROM player_addresses WHERE room=? AND nick=?',
                                                 ('alpha.example','EarlierNick'))},
                    {'2001:db8::10','198.51.100.7'})

 def test_06_client_cannot_forge_admin_event(self):
  k=Ed25519PrivateKey.generate();stamp=int(time.time());nonce=str(uuid.uuid4());body={'room':'play.neft.games','op':'puff','phase':'end','uuid':str(uuid.uuid4()),'kind':'admin_smoke','shape':'heart','color':12,'nick':'test'}
  payload=base64.b64encode(json.dumps(body).encode()).decode();envelope=dict(timestamp=stamp,nonce=nonce,payload=payload,key=base64.b64encode(k.public_key().public_bytes(Encoding.DER,PublicFormat.SubjectPublicKeyInfo)).decode(),signature=base64.b64encode(k.sign(f'{stamp}\n{nonce}\n{payload}'.encode())).decode())
  c=http.client.HTTPConnection('127.0.0.1',self.port);c.request('POST','/api',json.dumps(envelope),{'Content-Type':'application/json'});r=c.getresponse();self.assertEqual(r.status,200);r.read();c.close()
  with sqlite3.connect(self.root/'db.sqlite3') as db:
   sender,body=db.execute('SELECT sender,body FROM events ORDER BY id DESC LIMIT 1').fetchone();self.assertNotEqual(sender,'admin');self.assertNotIn('kind',json.loads(body))


 def test_10_admin_contact_exchange(self):
  room='contacts.example'
  with sqlite3.connect(self.root/'db.sqlite3') as db:
   db.executemany('INSERT INTO users(room,account,nick,uuid,dimension,seen) VALUES(?,?,?,?,?,?)',[
       (scope,'account-'+nick,nick,str(uuid.uuid4()),'minecraft:overworld',int(time.time()))
       for scope,nick in [(room,'sender'),(room,'receiver'),('other.example','outsider')]])
  request=dict(room=room,sender='sender',target='receiver',mode='request')
  self.assertEqual(self.req('api/contacts',request)[0],401)
  cookie,csrf=self.login('contacts')
  self.assertEqual(self.req('api/contacts',request,cookie=cookie)[0],403)
  self.assertEqual(self.req('api/contacts',dict(request,target='outsider'),cookie,csrf)[0],400)
  self.assertEqual(self.req('api/contacts',dict(request,target='sender'),cookie,csrf)[0],400)
  self.assertEqual(self.req('api/contacts',request,cookie,csrf)[0],200)
  with sqlite3.connect(self.root/'db.sqlite3') as db:
   self.assertEqual(db.execute('SELECT sender,target,state FROM contact_requests WHERE room=?',(room,)).fetchall(),[('account-sender','account-receiver','pending')])
   self.assertEqual(db.execute('SELECT count(*) FROM contacts WHERE room=?',(room,)).fetchone()[0],0)
  self.assertEqual(self.req('api/contacts',dict(request,mode='add'),cookie,csrf)[0],200)
  with sqlite3.connect(self.root/'db.sqlite3') as db:
   self.assertEqual(set(db.execute('SELECT account,peer FROM contacts WHERE room=?',(room,))),{('account-sender','account-receiver'),('account-receiver','account-sender')})
   self.assertEqual(db.execute('SELECT count(*) FROM contact_requests WHERE room=?',(room,)).fetchone()[0],0)
   self.assertEqual([row[0] for row in db.execute('SELECT action FROM admin_audit WHERE room=? ORDER BY id',(room,))],['contacts_request','contacts_add'])

 def test_admin_rejects_ambiguous_nicks(self):
  room = 'ambiguous.example'
  with sqlite3.connect(self.root/'db.sqlite3') as db:
   db.executemany('INSERT INTO users(room,account,nick,uuid,dimension,seen) VALUES(?,?,?,?,?,?)',
                  [(room,account,nick,str(uuid.uuid4()),'overworld',0)
                   for account,nick in [('account-alice','Alice'),('other-alice','alice'),('account-bob','Bob')]])
  cookie,csrf = self.login('ambiguous')
  self.assertEqual(self.req('api/contacts',dict(room=room,sender='ALICE',target='Bob',mode='add'),cookie,csrf)[0],400)
  self.assertEqual(self.req('api/phone',dict(room=room,action='player',nick='ALICE',number='41'),cookie,csrf)[0],400)
  entries = self.req('api/phone?room='+room,cookie=cookie)[2]['players']
  self.assertEqual([player['nick'] for player in entries],['Bob'])
