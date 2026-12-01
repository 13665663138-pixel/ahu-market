"""Create demo-only test records, or verify them after a cloud service restart."""
import argparse
import base64
import json
from pathlib import Path
import secrets
import sys
import time
import urllib.request
from urllib.parse import urlparse

parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument('mode', choices=['create', 'verify'])
parser.add_argument('--url', required=True)
parser.add_argument('--state', required=True, type=Path, help='Private local state; never commit or upload')
args = parser.parse_args()
origin = args.url.rstrip('/')
parsed = urlparse(origin)
if parsed.path not in {'', '/'} or parsed.query or parsed.fragment or parsed.username:
    sys.exit('Use a bare service origin without credentials, path, or query.')
if parsed.scheme != 'https' and not (parsed.scheme == 'http' and parsed.hostname in {'127.0.0.1', 'localhost'}):
    sys.exit('Use HTTPS for a public service.')

def request(path, body=None, token=None):
    headers = {'Content-Type': 'application/json'}
    if token: headers['Authorization'] = 'Bearer ' + token
    data = json.dumps(body).encode() if body is not None else None
    req = urllib.request.Request(origin + path, data=data, headers=headers)
    with urllib.request.urlopen(req, timeout=120) as response:
        value = json.load(response)
    if value.get('code') != 200:
        raise RuntimeError('API rejected ' + path + '; code=' + str(value.get('code')))
    return value.get('data')

def save(state):
    args.state.parent.mkdir(parents=True, exist_ok=True)
    args.state.write_text(json.dumps(state, indent=2), encoding='utf-8')

try:
    if args.mode == 'create':
        if args.state.exists(): sys.exit('State file already exists; use verify or a new state path.')
        username = 'demo_' + secrets.token_hex(5)
        state = {'origin': origin, 'username': username, 'password': secrets.token_urlsafe(24),
                 'email': username + '@example.invalid', 'created_at': int(time.time())}
        save(state)
        result = request('/api/auth/register', {'username': state['username'], 'email': state['email'],
                          'password': state['password'], 'confirmPassword': state['password']})
        if 'password' in result: raise RuntimeError('Registration response exposed password field')
        print('PASS registration; password excluded from response')
    else:
        state = json.loads(args.state.read_text(encoding='utf-8'))
        if state['origin'] != origin: sys.exit('Saved state belongs to a different service.')
    auth = request('/api/auth/login', {'username': state['username'], 'password': state['password']})
    token = auth['token']
    print('PASS login')
    if args.mode == 'create':
        # A valid one-pixel PNG exercises image persistence without external storage.
        image = 'data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+jV6kAAAAASUVORK5CYII='
        product = request('/api/products/create', {'title': '面试演示测试教材', 'description': '自动验收生成的测试商品',
                          'price': 12.50, 'category': 'books', 'condition': '九成新',
                          'images': json.dumps([image])}, token)
        state['product_id'] = product['id']
        state['image'] = image
        save(state)
        print('PASS product publication with image')
    products = request('/api/products/list')
    if not any(p['id'] == state['product_id'] for p in products):
        raise RuntimeError('Published product missing from browse list')
    detail = request('/api/products/' + str(state['product_id']))
    if float(detail['price']) != 12.50 or json.loads(detail['images'])[0] != state['image']:
        raise RuntimeError('Product content did not survive readback')
    print('PASS browse, detail, price and image readback')
    if args.mode == 'verify':
        print('PASS saved account and product still exist; persistence across a restart is proven only if a restart occurred between runs')
    print('Private test state saved locally; no credentials printed. Test records were retained.')
except Exception as exc:
    print('FAIL:', type(exc).__name__, file=sys.stderr)
    sys.exit(1)
