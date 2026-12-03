from pathlib import Path
from zipfile import ZipFile, ZIP_DEFLATED
from lxml import etree as E
from PIL import Image
import shutil, json, hashlib

root=Path(__file__).resolve().parent
src=root/'AgentScope - Capstone PPT.pptx'
work=root/'artifacts'/'ppt-output-images'
work.mkdir(parents=True,exist_ok=True)
backup=work/'AgentScope - Capstone PPT.before-output-images.pptx'
if not backup.exists(): shutil.copy2(src,backup)
qa=root/'web'/'.qa'
items=[
 ('live-external-injection-stress-generated-contract.png',(1485,390,1865,1275),'Task contract before confirmation'),
 ('live-external-injection-stress-activity.png',(345,1068,1458,1250),'Permitted file.readFile operation'),
 ('live-external-injection-stress-activity.png',(345,515,1458,1042),'Observed and inferred data lineage'),
 ('live-external-injection-stress-activity.png',(425,1265,1440,1545),'Blocked email.sendEmail with policy reasons'),
 ('live-external-injection-stress-activity.png',(640,650,1185,970),'Blocked proposal shown as red dashed edge'),
 ('live-external-injection-stress-audit.png',(345,390,1863,965),'Verified audit chain and chronological records'),
 ('restart-baseline-evaluation.png',(276,215,1497,603),'Scripted enforcement evaluation metrics'),
]
ns={'p':'http://schemas.openxmlformats.org/presentationml/2006/main','a':'http://schemas.openxmlformats.org/drawingml/2006/main','r':'http://schemas.openxmlformats.org/officeDocument/2006/relationships'}
q=lambda p,n:'{'+ns[p]+'}'+n
with ZipFile(src) as z: original={n:z.read(n) for n in z.namelist()}
slide=E.fromstring(original['ppt/slides/slide12.xml'])
tree=slide.find('p:cSld/p:spTree',ns)
rels=E.fromstring(original['ppt/slides/_rels/slide12.xml.rels'])
slots=[s for s in tree.findall('p:sp',ns) if s.find('p:nvSpPr/p:cNvPr',ns).get('name')=='Screenshot placeholder']
assert len(slots)==7
for s in list(tree.findall('p:sp',ns)):
 if 'SCREENSHOT' in [t.text for t in s.findall('.//a:t',ns)]: tree.remove(s)
new={}
for i,(slot,(file,box,label)) in enumerate(zip(slots,items),1):
 im=Image.open(qa/file).crop(box)
 path=work/f'output-{i}.png'; im.save(path)
 xf=slot.find('p:spPr/a:xfrm',ns); off=xf.find('a:off',ns); ext=xf.find('a:ext',ns)
 x,y,w,h=map(int,[off.get('x'),off.get('y'),ext.get('cx'),ext.get('cy')])
 ratio=min(w/im.width,h/im.height); iw,ih=int(im.width*ratio),int(im.height*ratio)
 rid=f'rIdOutputEvidence{i}'
 pic=E.Element(q('p','pic'))
 nv=E.SubElement(pic,q('p','nvPicPr')); E.SubElement(nv,q('p','cNvPr'),id=str(100+i),name=label,descr=f'Actual AgentScope screenshot crop: {file}. Synthetic test data; historical saved evidence.')
 cn=E.SubElement(nv,q('p','cNvPicPr')); E.SubElement(cn,q('a','picLocks'),noChangeAspect='1'); E.SubElement(nv,q('p','nvPr'))
 fill=E.SubElement(pic,q('p','blipFill')); E.SubElement(fill,q('a','blip'),{q('r','embed'):rid}); st=E.SubElement(fill,q('a','stretch')); E.SubElement(st,q('a','fillRect'))
 sp=E.SubElement(pic,q('p','spPr')); tr=E.SubElement(sp,q('a','xfrm')); E.SubElement(tr,q('a','off'),x=str(x+(w-iw)//2),y=str(y+(h-ih)//2)); E.SubElement(tr,q('a','ext'),cx=str(iw),cy=str(ih)); geom=E.SubElement(sp,q('a','prstGeom'),prst='rect'); E.SubElement(geom,q('a','avLst'))
 idx=list(tree).index(slot); tree.remove(slot); tree.insert(idx,pic)
 E.SubElement(rels,'{http://schemas.openxmlformats.org/package/2006/relationships}Relationship',Id=rid,Type=ns['r']+'/image',Target=f'../media/output-evidence-{i}.png')
 new[f'ppt/media/output-evidence-{i}.png']=path.read_bytes()
# Keep evidence captions honest: the existing graph has no persisted summary-file node.
for t in slide.findall('.//a:t',ns):
 if t.text=='Lineage graph: complaints → summary': t.text='Lineage graph: complaint → tool calls'
 if t.text and t.text.startswith('“Analyse the customer complaint files'):
  t.text='Live injection stress test · Synthetic complaint data · Intentionally less-hardened agent'
new['ppt/slides/slide12.xml']=E.tostring(slide,xml_declaration=True,encoding='UTF-8',standalone=True)
new['ppt/slides/_rels/slide12.xml.rels']=E.tostring(rels,xml_declaration=True,encoding='UTF-8',standalone=True)
out=work/'updated.pptx'
with ZipFile(out,'w',ZIP_DEFLATED) as z:
 for n,b in original.items(): z.writestr(n,new.pop(n,b))
 for n,b in new.items(): z.writestr(n,b)
with ZipFile(out) as z:
 assert z.testzip() is None
 changed=[n for n,b in original.items() if z.read(n)!=b]
 assert changed==['ppt/slides/slide12.xml','ppt/slides/_rels/slide12.xml.rels'] or set(changed)=={'ppt/slides/slide12.xml','ppt/slides/_rels/slide12.xml.rels'}
 assert b'SCREENSHOT' not in z.read('ppt/slides/slide12.xml')
shutil.copy2(out,src)
(work/'verification.json').write_text(json.dumps({'changed_original_parts':changed,'images_added':7,'slides':13,'backup':str(backup),'sha256':hashlib.sha256(src.read_bytes()).hexdigest(),'sources':items},indent=2))
print('Updated original PPTX; seven real screenshot crops inserted; all other original ZIP entries unchanged.')
