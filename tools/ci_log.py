import base64, gzip, json, os, sys, urllib.request, urllib.error

path = sys.argv[1]
name = 'ci-' + os.path.splitext(os.path.basename(path))[0] + '.log.gz'
data = gzip.compress(open(path, 'rb').read()[-900000:])
repo = os.environ['GITHUB_REPOSITORY']
token = os.environ.get('GH_TOKEN', '')
base = 'https://api.github.com/repos/' + repo + '/contents/' + name

def call(method, url, body=None):
    r = urllib.request.Request(url, data=body, method=method, headers={
        'Authorization': 'Bearer ' + token,
        'Accept': 'application/vnd.github+json',
        'Content-Type': 'application/json',
    })
    try:
        return json.load(urllib.request.urlopen(r))
    except urllib.error.HTTPError as e:
        print('github', method, e.code, e.read()[:300])
        return {}

sha = call('GET', base + '?t=' + str(os.getpid())).get('sha')
body = {
    'message': 'CI log: ' + os.path.basename(path),
    'content': base64.b64encode(data).decode(),
    'branch': 'main',
}
if sha:
    body['sha'] = sha
print('uploaded', call('PUT', base, json.dumps(body).encode()).get('content', {}).get('sha'))
