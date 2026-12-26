import sys; from PIL import Image
D='../app/src/main/res/drawable-nodpi'
bg=Image.open(f'{D}/bg.webp').convert('RGBA').resize((960,540))
import json
meta=json.load(open('/home/claude/tools/meta.json'))
def fp(n):
    im=bg.copy(); g=Image.open(f'{D}/{n}.webp').convert('RGBA'); x,y,_,_=meta[n]; im.alpha_composite(g,(x,y)); return im
ids=[0,2,4,6,8,9]
sheet=Image.new('RGB',(1440,1620))
for k,i in enumerate(ids): sheet.paste(fp(f'fp_{i}').resize((720,405)),((k%2)*720,(k//2)*405))
sheet.crop((0,0,1440,1215)).save('/home/claude/tools/fp.png')
