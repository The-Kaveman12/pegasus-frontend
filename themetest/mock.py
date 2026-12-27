
import http.server, json, time, urllib.parse
class H(http.server.BaseHTTPRequestHandler):
    def do_GET(s):
        p=urllib.parse.unquote(s.path.split("?")[0]); B="http://10.0.2.2:8000/"
        ok=s.headers.get("Authorization")=="Bearer test"
        time.sleep(.3)
        if p.startswith("/search/"):
            t=p.split("/")[-1]; d=[] if t=="Contacts" else [{"id":7,"name":t}]
        elif p.startswith("/heroes/"): d=[{"url":B+"big.png","width":3840,"height":1240},{"url":B+"hero.png","width":1920,"height":620}]
        elif p.startswith("/logos/"): d=[{"url":B+"icon.png"}]
        else:
            b=open("themetest"+p.replace("big","hero"),"rb").read(); time.sleep(.7)
            s.send_response(200); s.send_header("Content-Type","image/png"); s.send_header("Content-Length",str(len(b))); s.end_headers(); s.wfile.write(b); return
        b=json.dumps({"success":True,"data":d}).encode()
        s.send_response(200 if ok else 401); s.send_header("Content-Length",str(len(b))); s.end_headers(); s.wfile.write(b)
http.server.ThreadingHTTPServer(("0.0.0.0",8000),H).serve_forever()
