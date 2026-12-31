import base64,hashlib,json,secrets,struct,tempfile,time,unittest
from pathlib import Path
from cryptography.hazmat.primitives.asymmetric.ed25519 import Ed25519PrivateKey
from cryptography.hazmat.primitives.serialization import Encoding,PublicFormat
from server import Relay
class ContactTests(unittest.TestCase):
 def setUp(self):
  self.temp=tempfile.TemporaryDirectory();self.path=Path(self.temp.name)/'db.sqlite3';self.relay=Relay(self.path)
  self.keys={n:Ed25519PrivateKey.generate() for n in ('a','b','c')}
  self.ids={n:hashlib.sha256(k.public_key().public_bytes(Encoding.DER,PublicFormat.SubjectPublicKeyInfo)).hexdigest() for n,k in self.keys.items()}
  for n in self.keys:self.req(n)
 def tearDown(self):self.temp.cleanup()
 def req(self,n,op='sync',room='server.example',*,media=False,**kw):
  key=self.keys[n];stamp=int(time.time());nonce=secrets.token_hex(12)
  p=base64.b64encode(json.dumps(dict(room=room,op=op,nick=n,uuid='uuid-'+n,**kw)).encode()).decode()
  return self.relay.handle(dict(timestamp=stamp,nonce=nonce,payload=p,key=base64.b64encode(key.public_key().public_bytes(Encoding.DER,PublicFormat.SubjectPublicKeyInfo)).decode(),signature=base64.b64encode(key.sign(f'{stamp}\n{nonce}\n{p}'.encode())).decode()),media=media)
 def invite(self):return self.req('a','contact_request',targetUuid='uuid-b')
 def accept(self):return self.req('b','contact_accept',target=self.ids['a'])
 def test_mutual_persistence_and_privacy(self):
  self.assertEqual([u['account'] for u in self.req('a')['users']],[self.ids['a']])
  with self.assertRaises(ValueError):self.req('a','message',target=self.ids['b'],body='hello')
  self.invite();self.assertEqual(len(self.req('b')['contactRequests']),1)
  self.assertEqual(self.req('c')['contactRequests'],[])
  self.assertEqual(len(self.req('a')['users']),1)
  with self.assertRaises(ValueError):self.req('c','contact_accept',target=self.ids['a'])
  self.assertEqual(len(self.accept()['users']),2)
  self.req('a','message',target=self.ids['b'],body='hello')
  self.req('b','message',target=self.ids['a'],body='hi')
  self.relay=Relay(self.path)
  self.assertEqual(len(self.req('a')['users']),2)
  self.assertEqual(len(self.req('b')['messages']),2)
  self.assertEqual(self.req('c')['messages'],[])
  self.assertEqual(len(self.req('a',room='other.example')['users']),1)
  self.assertEqual(self.req('b')['contactRequests'],[])
 def test_decline_cooldown_and_expiry(self):
  self.invite();self.req('b','contact_decline',target=self.ids['a'])
  self.assertEqual(self.req('b')['contactRequests'],[])
  self.assertEqual(len(self.req('a')['users']),1)
  with self.assertRaises(ValueError):self.invite()
  with self.relay.db() as db:db.execute('UPDATE contact_requests SET at=?',(int(time.time())-61,))
  self.invite()
  with self.relay.db() as db:db.execute('UPDATE contact_requests SET at=?',(int(time.time())-604801,))
  self.assertEqual(self.req('b')['contactRequests'],[])
  with self.assertRaises(ValueError):self.accept()
 def test_offline_wrong_room_duplicate_uuid_and_groups(self):
  with self.assertRaises(ValueError):self.req('a','contact_request',room='other.example',targetUuid='uuid-b')
  with self.relay.db() as db:db.execute('UPDATE users SET seen=0 WHERE account=?',(self.ids['b'],))
  with self.assertRaises(ValueError):self.invite()
  self.req('b')
  with self.relay.db() as db:db.execute('UPDATE users SET uuid=? WHERE account=?',('uuid-b',self.ids['c']))
  with self.assertRaises(ValueError):self.invite()
  self.req('c')
  with self.assertRaises(ValueError):self.req('a','group',name='unsolicited',members=[self.ids['b']])
  self.invite();self.accept();g=self.req('a','group',name='friends',members=[self.ids['b']])['groups'][0]['id']
  self.req('b','message',target=g,body='group works')
  self.assertEqual(len(self.req('b')['messages']),1)
 def test_batched_attachments_and_four(self):
  target=self.ids['b']
  digest='a'*64
  parts=['[vw-photo:1]'+digest+f':{index}:20:'+('A'*1600) for index in range(20)]
  with self.assertRaises(ValueError):self.req('a','attachment',target=target,parts=parts)
  self.assertIn('error',self.req('a','four',action='invite',target=target)['four'])
  self.invite();self.accept()
  self.assertEqual(self.req('a')['attachmentProtocol'],1)
  with self.assertRaises(ValueError):self.req('a','attachment',target=target,parts=parts+['invalid'])
  self.assertEqual(self.req('b')['messages'],[])
  for _ in range(2):self.req('a','attachment',target=target,parts=parts)
  self.assertEqual([row['body'] for row in self.req('b')['messages']],parts)
  self.assertEqual(self.req('c')['messages'],[])
  match=self.req('a','four',action='invite',target=target)['four']['match']
  match_id=match['id']
  self.assertEqual(self.req('b')['four']['match']['seat'],2)
  self.assertEqual(self.req('b',room='other.example')['four'],{})
  self.assertIn('error',self.req('c','four',action='accept',id=match_id)['four'])
  self.req('b','four',action='accept',id=match_id)
  self.assertIn('error',self.req('b','four',action='drop',id=match_id,column=0)['four'])
  self.assertIn('error',self.req('a','four',action='drop',id=match_id,column=7)['four'])
  for n,column in [('a',0),('b',0),('a',1),('b',1),('a',2),('b',2),('a',3)]:
   self.assertNotIn('error',self.req(n,'four',action='drop',id=match_id,column=column)['four'])
  other=self.req('b')['four']['match']
  self.assertEqual((other['state'],other['winner'],other['board'][-7:-3]),('finished',1,[1]*4))
  self.assertIn('error',self.req('b','four',action='drop',id=match_id,column=3)['four'])

 def test_tictactoe_only_participants_can_play(self):
  def act(n,action,**kw):
   return self.req(n,'tictactoe',action=action,**kw)['tictactoe']
  target=self.ids['b']
  self.assertIn('error',act('a','invite',target=target))
  self.invite();self.accept()
  match=act('a','invite',target=target)['match']
  game_id=match['id']
  self.assertEqual(match['board'],[0]*9)
  self.assertEqual(self.req('b')['tictactoe']['match']['seat'],2)
  self.assertEqual(self.req('b',room='other.example')['tictactoe'],{})
  self.assertEqual(self.req('a')['four'],{})
  self.assertIn('error',act('c','accept',id=game_id))
  self.assertIn('error',act('a','accept',id=game_id))
  self.assertIn('error',act('a','play',id=game_id,cell=0))
  self.assertEqual(act('b','accept',id=game_id)['match']['state'],'playing')
  self.assertIn('error',act('b','play',id=game_id,cell=0))
  self.assertIn('error',act('a','play',id=game_id,cell=True))
  self.assertIn('error',act('a','play',id=game_id,cell=9))
  self.assertNotIn('error',act('a','play',id=game_id,cell=0))
  self.assertIn('error',act('b','play',id=game_id,cell=0))
  for player,cell in [('b',1),('a',4),('b',2),('a',8)]:
   self.assertNotIn('error',act(player,'play',id=game_id,cell=cell))
  result=self.req('b')['tictactoe']['match']
  self.assertEqual((result['state'],result['winner'],result['board']),('finished',1,[1,2,2,0,1,0,0,0,1]))
  self.assertIn('error',act('b','play',id=game_id,cell=6))
  match=act('b','invite',target=self.ids['a'])['match']
  self.assertNotEqual(match['id'],game_id)


 def start_game(self, game):
  self.invite();self.accept()
  match=self.req('a',game,action='invite',target=self.ids['b'])[game]['match']
  self.assertNotIn('match',self.req('c')[game])
  return self.req('b',game,action='accept',id=match['id'],revision=match['revision'])[game]['match']

 def test_battleship_fleet_and_turns(self):
  match=self.start_game('battleship')
  self.assertEqual(match['board'],[0]*36)
  self.assertEqual(match['fleet'].count(3),8)
  self.assertIn('error',self.req('b','battleship',action='fire',id=match['id'],cell=0)['battleship'])
  first=self.req('a','battleship',action='fire',id=match['id'],cell=0)['battleship']['match']
  self.assertIn(first['board'][0],(1,2,4))
  self.assertNotIn(3,first['board'])
  second=self.req('b','battleship',action='fire',id=match['id'],cell=2)['battleship']['match']
  self.assertEqual(second['fleet'][0],first['board'][0])
  self.assertIn('error',self.req('a','battleship',action='fire',id=match['id'],cell=0)['battleship'])

 def test_battleship_manual_setup(self):
  self.invite();self.accept()
  game=self.req('a','battleship',action='invite',target=self.ids['b'],fleetSetup=True)['battleship']['match']
  game_id=game['id']
  match=self.req('b','battleship',action='accept',id=game_id,fleetSetup=True)['battleship']['match']
  self.assertEqual((match['state'],match['ready'],match['fleet']),('setup',False,[0]*36))
  revision=match['revision']
  def place(actor,placements):
   return self.req(actor,'battleship',action='fleet',id=game_id,revision=revision,placements=placements)['battleship']
  self.assertIn('error',place('a',[8,13,20,68]))
  self.assertIn('error',place('a',[0,2,20,68]))
  self.assertIn('error',place('a',[False,13,20,68]))
  self.assertIn('error',place('c',[0,13,20,68]))
  self.assertIn('error',self.req('a','battleship',action='fire',id=game_id,cell=0)['battleship'])
  fleet_a=[0,13,20,68]
  waiting=place('a',fleet_a)['match']
  self.assertEqual((waiting['state'],waiting['ready'],waiting['fleet'].count(3)),('setup',True,8))
  self.assertEqual(place('a',fleet_a)['match']['revision'],waiting['revision'])
  self.assertIn('error',place('a',[0,13,20,70]))
  other=self.req('b')['battleship']['match']
  self.assertEqual((other['board'],other['fleet'],other['ready']),([0]*36,[0]*36,False))
  # Both confirmations can use the same setup revision.
  playing=place('b',[1,6,40,70])['match']
  self.assertEqual((playing['state'],playing['seat'],playing['turn']),('playing',2,1))
  shot=self.req('a','battleship',action='fire',id=game_id,cell=0,revision=playing['revision'])['battleship']['match']
  self.assertEqual((shot['board'][0],shot['board'].count(0),shot['turn']),(2,35,2))

 def test_battleship_new_invite_to_old_client(self):
  self.invite();self.accept()
  game=self.req('a','battleship',action='invite',target=self.ids['b'],fleetSetup=True)['battleship']['match']
  match=self.req('b','battleship',action='accept',id=game['id'])['battleship']['match']
  self.assertEqual((match['state'],match['fleet'].count(3)),('playing',8))

 def test_chess_fools_mate(self):
  match=self.start_game('chess')
  self.assertEqual(len(self.req('a')['chess']['match']['moves']),20)
  def square(name):return (8-int(name[1]))*8 + ord(name[0])-ord('a')
  initial=match['revision']
  for index, (player, turn) in enumerate((('a','f2f3'),('b','e7e5'),('a','g2g4'),('b','d8h4'))):
   move=square(turn)*64+square(turn[2:])
   response=self.req(player,'chess',action='play',id=match['id'],cell=move,revision=initial+index)['chess']
   self.assertNotIn('error',response)
  self.assertEqual((response['match']['state'],response['match']['winner'],response['match']['check']),('finished',2,True))

 def test_color_cards_hidden_hand_and_revision(self):
  from color_cards import DRAW
  match=self.start_game('colorcards')
  self.assertEqual(len(match['board']),7)
  self.assertEqual(match['otherCount'],7)
  first=self.req('a','colorcards',action='play',id=match['id'],cell=DRAW,revision=match['revision'])['colorcards']['match']
  self.assertEqual((len(first['board']),first['turn']),(8,2))
  self.assertIn('error',self.req('b','colorcards',action='play',id=match['id'],cell=DRAW,revision=match['revision'])['colorcards'])
  response=self.req('b','colorcards',action='play',id=match['id'],cell=DRAW,revision=first['revision'])['colorcards']
  self.assertEqual((len(response['match']['board']),response['match']['otherCount']),(8,8))
  left=self.req('a')['colorcards']['match']
  self.assertNotEqual(left['board'],response['match']['board'])

 def test_race_accepts_two_independent_finishes(self):
  match=self.start_game('birdrace')
  self.assertEqual(match['seed'],self.req('a')['birdrace']['match']['seed'])
  for player, score in (('a',6),('b',8)):
   result=self.req(player,'birdrace',action='finish',id=match['id'],cell=score,revision=match['revision'])['birdrace']
   self.assertNotIn('error',result)
  self.assertEqual((result['match']['state'],result['match']['board'],result['match']['winner']),('finished',[6,8],2))
  entry=self.req('a','courierrace',action='invite',target=self.ids['b'])['courierrace']
  self.assertEqual(entry['match']['board'],[-1,-1])

 def test_shared_pet_care(self):
  match=self.start_game('petroom')
  first=self.req('a','petroom',action='care',id=match['id'],cell=0,revision=match['revision'])['petroom']['match']
  self.assertEqual(first['board'],[100,75,90,1])
  self.assertEqual(self.req('b')['petroom']['match']['board'],first['board'])
  self.assertIn('error',self.req('b','petroom',action='care',id=match['id'],cell=1,revision=first['revision'])['petroom'])

 def test_video_delivery_and_access(self):
  from video_attachments import PREFIX,RETENTION
  def chunk(tag,body):
   return tag+struct.pack('<I',len(body))+body+(b'\0' if len(body)%2 else b'')
  # Synthetic JPEG markers suffice for the relay's structural check.
  # The two-client game fixture covers decoding its own real camera footage.
  header=chunk(b'avih',struct.pack('<14I',100_000,0,0,16,2,0,1,4096,96,72,0,0,0,0))
  frames=chunk(b'00dc',b'\xff\xd8example\xff\xd9')*2
  clip=chunk(b'RIFF',b'AVI '+chunk(b'LIST',b'hdrl'+header)+chunk(b'LIST',b'movi'+frames))
  encoded=base64.b64encode(clip).decode()
  video_id='a'*32
  post=dict(target=self.ids['b'],id=video_id,video=encoded)
  fetch=dict(sender=self.ids['a'],id=video_id,media=True)
  with self.assertRaises(ValueError):self.req('a','video_send',media=True,**post)
  self.invite();self.accept()
  with self.assertRaises(ValueError):self.req('a','video_send',**post)
  with self.assertRaises(ValueError):
   self.req('a','video_send',media=True,**dict(post,video=base64.b64encode(clip[:-4]).decode()))
  self.assertEqual(self.req('a','video_send',media=True,**post),{'video':video_id})
  self.assertEqual(self.req('a','video_send',media=True,**post),{'video':video_id})
  self.assertEqual([m['body'] for m in self.req('b')['messages']],[PREFIX+video_id+':1'])
  self.assertEqual(self.req('b','video_get',**fetch),{'video':encoded})
  self.assertEqual(self.req('a','video_get',**fetch),{'video':encoded})
  with self.assertRaises(ValueError):self.req('c','video_get',**fetch)
  with self.assertRaises(ValueError):self.req('b','video_get',room='other.example',**fetch)
  with self.assertRaises(ValueError):self.req('a','message',target=self.ids['b'],body=PREFIX+video_id+':1')
  with self.relay.db() as db:
   db.execute('UPDATE video_attachments SET at=?',(int(time.time())-RETENTION-1,))
  with self.assertRaises(ValueError):self.req('b','video_get',**fetch)

 def test_idea_receipt_and_private_storage(self):
  request_id='eed86082-dd72-4150-8d16-0d9628bba010'
  idea=self.req('a','idea',id=request_id,body='  Add a map widget  ')
  self.assertEqual(idea['idea'],{'id':request_id})
  self.assertEqual(self.req('a','idea',id=request_id,body='duplicate')['idea'],idea['idea'])
  self.assertIn('error',self.req('a','idea',id='eed86082-dd72-4150-8d16-0d9628bba011',body='another')['idea'])
  self.assertNotIn('Add a map widget',json.dumps(self.req('b')))
  with self.relay.db() as db:
   self.assertEqual([row['body'] for row in db.execute('SELECT body FROM ideas')],['Add a map widget'])

if __name__=='__main__':unittest.main()
