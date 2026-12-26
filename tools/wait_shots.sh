# tunggu run "Tangkapan layar" terbaru lalu ekstrak gambarnya
R=z5576079-del/DuelZ-; sha=$(git rev-parse HEAD); sleep 15
id=$(gh run list --repo $R -w screens.yml -L 5 --json databaseId,headSha -q ".[]|select(.headSha==\"$sha\")|.databaseId" | head -1)
timeout 560 gh run watch $id --repo $R >/dev/null 2>&1
gh run view $id --repo $R --json conclusion -q .conclusion
rm -rf /home/claude/tools/shots; mkdir -p /home/claude/tools/shots
gh run view $id --repo $R --log > /home/claude/tools/shots.log 2>/dev/null
python3 -I tools/fetch_shots.py /home/claude/tools/shots < /home/claude/tools/shots.log
ls /home/claude/tools/shots
python3 - <<'PY'
from PIL import Image, ImageDraw
import glob, os
fs=sorted(glob.glob('/home/claude/tools/shots/*.jpg'))
if fs:
    im0=Image.open(fs[0]); w,h=im0.size
    sheet=Image.new('RGB',(w*2,h*((len(fs)+1)//2)),(255,0,255))
    for i,f in enumerate(fs):
        sheet.paste(Image.open(f),((i%2)*w,(i//2)*h)); ImageDraw.Draw(sheet).text(((i%2)*w+w//2,(i//2)*h+h-14),os.path.basename(f),fill=(255,0,255))
    sheet.save('/home/claude/tools/sheetshots.png')
PY
