import sys, base64, re
name, buf, out = None, [], sys.argv[1]
for line in sys.stdin:
    body = line.rstrip('\n').split('\t')[-1]
    body = body.split(' ', 1)[1] if re.match(r'^\d{4}-\d\d-\d\dT\S+ ', body) else body
    if body.startswith('SHOT-BEGIN '): name, buf = body.split()[1], []
    elif body.startswith('SHOT-END ') and name:
        open(f'{out}/{name}.jpg', 'wb').write(base64.b64decode(''.join(buf))); name = None
    elif name: buf.append(body.strip())
