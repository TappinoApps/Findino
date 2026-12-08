# Richtet ein auf 4:3 erweitertes Bild am alten 16:9-Bild aus und verschiebt die Boxen aus tools/bilder.json.
# Aufruf: python3 tools/ausrichten.py <id> <altes Bild> <neues Bild> <Ausgabeordner>
# Ergebnis im Ausgabeordner: q.png (1280x960), entry.json (Eintrag mit verschobenen Boxen), align.jpg (Kontrolle)
import sys,json,cv2,numpy as np
from PIL import Image
lid,oldp,newp,out=sys.argv[1:5]
old=np.asarray(Image.open(oldp).convert('RGB'))
new=np.asarray(Image.open(newp).convert('RGB').resize((1280,960),Image.LANCZOS))
Image.fromarray(new).save(f'{out}/q.png')
g1=cv2.cvtColor(old,cv2.COLOR_RGB2GRAY); g2=cv2.cvtColor(new,cv2.COLOR_RGB2GRAY)
orb=cv2.ORB_create(5000); k1,d1=orb.detectAndCompute(g1,None); k2,d2=orb.detectAndCompute(g2,None)
m=cv2.BFMatcher(cv2.NORM_HAMMING,crossCheck=True).match(d1,d2)
p1=np.float32([k1[x.queryIdx].pt for x in m]); p2=np.float32([k2[x.trainIdx].pt for x in m])
M,inl=cv2.estimateAffinePartial2D(p1,p2,ransacReprojThreshold=3)
s=np.hypot(M[0,0],M[1,0]); print('matches',len(m),'inliers',int(inl.sum()),'scale %.3f rot %.2f tx %.1f ty %.1f'%(s,np.degrees(np.arctan2(M[1,0],M[0,0])),M[0,2],M[1,2]))
# per-region residual: warp old into new and compare
w=cv2.warpAffine(old,M,(1280,960)); mask=cv2.warpAffine(np.ones(old.shape[:2],np.uint8),M,(1280,960))>0
d=np.abs(w.astype(int)-new.astype(int)).mean(-1); print('mean abs diff in overlap %.1f'%d[mask].mean())
cfg=[x for x in json.load(open('/home/user/findino/tools/bilder.json')) if x['id']==lid][0]
for dd in cfg['diffs']:
  x0,y0,x1,y1=dd['box']; pts=np.float32([[x0,y0],[x1,y1]]); t=cv2.transform(pts[None],M)[0]
  nb=[int(round(v)) for v in (t[0,0],t[0,1],t[1,0],t[1,1])]
  reg=mask[nb[1]:nb[3],nb[0]:nb[2]]; dif=d[nb[1]:nb[3],nb[0]:nb[2]].mean()
  print(f"  {dd['text'][:40]:40s} box {dd['box']} -> {nb}  diff {dif:.1f}")
  dd['box']=nb
cfg['file']=f'tools/quelle/{lid}_43.png'
json.dump(cfg,open(f'{out}/entry.json','w'),ensure_ascii=False,indent=1)
Image.fromarray(np.hstack([w,new])).resize((1280,480)).save(f'{out}/align.jpg',quality=80)
