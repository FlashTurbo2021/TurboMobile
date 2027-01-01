"""Release regression audit; this is not a licensing or platform eligibility determination."""
from pathlib import Path
import sys,zipfile,json,re,io

# These classes recognize items from a separately installed KSEPSP resource pack.
kseps_compatibility = {
 f'{package}/{name}'
 for package in ('flashturbo/turbomobile', 'com/createfly/vaporworks')
 for name in ('clientonly/ClientSmoke.class', 'clientonly/KsepsMonitors.class',
              'clientonly/FramedDeviceModels.class', 'client/PhoneScreen.class')
}


def texture_exists(texture, names):
    namespace, separator, path = texture.partition(':')
    return not separator or namespace == 'minecraft' or f'assets/{namespace}/textures/{path}.png' in names


def atlas_sprites(archive, names):
    sprites = set()
    for name in names:
        if not re.fullmatch(r'assets/[^/]+/atlases/.+\.json', name):
            continue
        for source in json.loads(archive.read(name)).get('sources', []):
            if source.get('type') in ('single', 'minecraft:single') and texture_exists(source['resource'], names):
                sprites.add(source.get('sprite', source['resource']))
    return sprites


for arg in sys.argv[1:]:
 path=Path(arg);failures=[]
 with zipfile.ZipFile(path) as archive:
  names=set(archive.namelist())
  sprites=atlas_sprites(archive,names)
  if 'assets.zip' in names:failures.append('Obsolete original-content archive: assets.zip')
  for name in names:
   if re.search(r'(?i)(\.wad$|/createbb/|/brokenbad/|/source/oem/|/bloom\.png$|/kseps/)',name):failures.append('Excluded path: '+name)
   if name.endswith(('.class','.json')):
    content=archive.read(name)
    if re.search(rb'(?i)(Vaporesso|XROS|Geekvape|Ephedra|White Meth|Blue Meth|Broken Bad)',content) or (name not in kseps_compatibility and re.search(rb'(?i)KSEPS',content)):
     failures.append('Excluded term: '+name)
   if '/models/' in name and name.endswith('.json'):
    data=json.loads(archive.read(name))
    for value in data.get('textures',{}).values():
     if value.startswith('#') or ':' not in value:continue
     if not texture_exists(value,names) and value not in sprites:failures.append('Missing model texture: '+name+' -> '+value)
   if name.endswith('runtime-sources.zip'):
    with zipfile.ZipFile(io.BytesIO(archive.read(name))) as source:
     if any(n.lower().endswith('.wad') for n in source.namelist()):failures.append('WAD inside runtime source archive')
  if failures:raise SystemExit('\n'.join(failures))
  print(f'PASS {path.name}: {len(names)} entries; no excluded paths/terms/WAD; all custom model textures resolve')
