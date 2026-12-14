import re, sys, urllib.request, urllib.error

UA = "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120 Mobile Safari/537.36"
ALPH = "0123456789abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ"

def get(url, referer="https://tooniboy.xyz/"):
    req = urllib.request.Request(url, headers={"User-Agent": UA, "Referer": referer, "Accept-Encoding": "identity"})
    try:
        r = urllib.request.urlopen(req, timeout=20)
        return r.status, r.geturl(), r.read().decode("utf-8", "replace")
    except urllib.error.HTTPError as e:
        return e.code, url, e.read().decode("utf-8", "replace")
    except Exception as e:
        return 0, url, "ERR %s" % e

def to_int(tok, base):
    n = 0
    for ch in tok:
        d = ALPH.index(ch)
        if d >= base:
            raise ValueError
        n = n * base + d
    return n

def unpack_all(text):
    out = []
    pat = re.compile(r"\}\('((?:[^'\\]|\\.)*)',\s*(\d+),\s*(\d+),\s*'((?:[^'\\]|\\.)*)'\.split\('\|'\)", re.S)
    for m in pat.finditer(text):
        payload = re.sub(r"\\(.)", lambda x: x.group(1), m.group(1))
        base = int(m.group(2))
        words = m.group(4).split("|")
        def repl(t):
            try:
                i = to_int(t.group(0), base)
                return words[i] if i < len(words) and words[i] else t.group(0)
            except (ValueError, IndexError):
                return t.group(0)
        out.append(re.sub(r"\b\w+\b", repl, payload))
    return out

def trim(t, n=60):
    return re.sub(r"(https?:\\?/\\?/[^\"'\s]{%d})[^\"'\s]*" % n, r"\1...", t)

def blakiteapi(url):
    print("#" * 8, "blakiteapi", url)
    st, final, body = get(url)
    print(st, final, len(body))
    i = body.find("window.CFG=")
    print("CFG:", trim(body[i:i + 1800], 70) if i != -1 else "not found")
    lines = body.splitlines()
    for k, line in enumerate(lines):
        if "QUALITY LIST" in line:
            for l in lines[max(0, k - 2):k + 34]:
                print("  |", l[:230])
            break

def filesforever(url):
    print("#" * 8, "filesforever", url)
    st, final, body = get(url)
    print(st, final, len(body))
    srcs = re.findall(r'<script[^>]+src=["\']([^"\']+)', body)
    print("script srcs:", srcs)
    lines = body.splitlines()
    for k, line in enumerate(lines):
        if "loadFirstAvailableVideo" in line or re.search(r"\bsources\b", line):
            for l in lines[max(0, k - 12):k + 4]:
                print("  |", l[:200])
            break
    skip = re.compile(r"histats|googletag|google-analytics|cloudflareinsights|jquery|bootstrap|cdnjs|jsdelivr|fonts")
    for s in srcs:
        if skip.search(s):
            continue
        full = s if s.startswith("http") else re.sub(r"^(https?://[^/]+).*$", r"\1", final) + (s if s.startswith("/") else "/" + s)
        st2, f2, js = get(full, final)
        print("--- external:", full, st2, len(js))
        n = 0
        for l in js.splitlines():
            if re.search(r"sources|loadFirstAvailableVideo|m3u8|\.mp4|fetch\(|ajax|/api", l) and n < 12:
                print("  >", l.strip()[:230]); n += 1

def ravok(url):
    print("#" * 8, "ravok", url)
    st, final, body = get(url)
    print(st, final, len(body))
    for t in unpack_all(body):
        print("UNPACKED:", trim(t))
    st, f, js = get("https://ravok.buzz/player/assets/scripts.php?v=7", url)
    print("scripts.php", st, len(js))
    n = 0
    for l in js.splitlines():
        if re.search(r"ajax|fetch\(|/api|\.php|sources|\.m3u8|\.mp4|post\(", l) and n < 12:
            print("  >", l.strip()[:240]); n += 1

if __name__ == "__main__":
    blakiteapi("https://blakiteapi.xyz/embed/207347/1-1")
    filesforever("https://filesforever.link/embed/c3he0fw")
    ravok("https://ravok.buzz/video/0283ed0eee6998607137643223c4e475")
