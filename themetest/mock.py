
import http.server, json, time, urllib.parse
class H(http.server.BaseHTTPRequestHandler):
    def do_GET(s):
        p=urllib.parse.unquote(s.path.split("?")[0]); B="http://10.0.2.2:8000/"
        ok=s.headers.get("Authorization")=="Bearer test"
        time.sleep(.3)
        if p.startswith("/search/"):
            t=p.split("/")[-1]; d=[] if t=="Contacts" else [{"id":9,"name":"Other "+t},{"id":7,"name":t,"release_date":1529020800},{"id":8,"name":t+" Deluxe"}]
        elif p=="/heroes/game/8": d=[{"url":B+"photo.jpg","thumb":B+"photo.jpg","width":1920,"height":620}]
        elif p=="/heroes/game/9": d=[]
        elif p=="/heroes/game/7": d=[{"url":B+"big.png","thumb":B+"hero.png?t","width":3840,"height":1240},{"url":B+"hero.png","thumb":B+"hero.png?t","width":1920,"height":620},{"url":B+"photo.jpg","thumb":B+"photo.jpg?t","width":1920,"height":620},{"url":B+"pic2.png","thumb":B+"pic2.png?t","width":1920,"height":620}]
        elif p.startswith("/heroes/"): d=[{"url":B+"big.png","width":3840,"height":1240},{"url":B+"hero.png","width":1920,"height":620}]
        elif p.startswith("/grids/"): d=[{"url":B+"pic%d.png"%k,"thumb":B+"pic%d.png?t"%k,"width":1024 if k else 512,"height":1024 if k else 512} for k in range(5 if p.endswith("/7") else 1)]*(3 if p.endswith("/7") else 1)
        elif p.startswith("/icons/"): d=[{"url":B+"icon.png","thumb":B+"icon.png","width":256,"height":256},{"url":B+"missing.png","thumb":B+"missing.png","width":256,"height":256}]
        elif p.startswith("/logos/"): d=[{"url":B+"icon.png"}]
        else:
            b=open("themetest"+p.replace("big","hero"),"rb").read(); time.sleep(.7)
            s.send_response(200); s.send_header("Content-Type","image/png"); s.send_header("Cache-Control","public, max-age=31536000"); s.send_header("Content-Length",str(len(b))); s.end_headers(); s.wfile.write(b); return
        b=json.dumps({"success":True,"data":d}).encode()
        s.send_response(200 if ok else 401); s.send_header("Content-Length",str(len(b))); s.end_headers(); s.wfile.write(b)
http.server.ThreadingHTTPServer(("0.0.0.0",8000),H).serve_forever()
