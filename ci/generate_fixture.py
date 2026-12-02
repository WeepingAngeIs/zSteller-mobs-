"""Generate the original empty 16x12x16 GameTest template on the hosted runner."""
import gzip,struct,pathlib
def text(s):
 b=s.encode();return struct.pack('>H',len(b))+b
def named(t,k,b):return bytes([t])+text(k)+b
def ints(a):return bytes([3])+struct.pack('>i',len(a))+b''.join(struct.pack('>i',v) for v in a)
root=named(3,'DataVersion',struct.pack('>i',3955))
root+=named(9,'size',ints([16,12,16]))
root+=named(9,'palette',bytes([10])+struct.pack('>i',1)+named(8,'Name',text('minecraft:air'))+b'\x00')
root+=named(9,'blocks',bytes([10])+struct.pack('>i',0))
root+=named(9,'entities',bytes([10])+struct.pack('>i',0))+b'\x00'
for namespace in ('stellarmobsevidence', 'stellaroneupevidence'):
 p=pathlib.Path(f'src/evidence/resources/data/{namespace}/structure/empty.nbt')
 p.parent.mkdir(parents=True,exist_ok=True)
 p.write_bytes(gzip.compress(b'\x0a\x00\x00'+root,mtime=0))
print('Generated original empty GameTest templates in independent suite namespaces')
