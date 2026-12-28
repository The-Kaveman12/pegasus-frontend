import json
def make(name, axis, key):
    ab=lambda c:{"code":c,"info":{"value":0,"minimum":0,"maximum":255,"fuzz":0,"flat":0,"resolution":0}}
    st=lambda c:{"code":c,"info":{"value":0,"minimum":-32768,"maximum":32767,"fuzz":0,"flat":0,"resolution":0}}
    o=[{"id":1,"command":"register","name":"Test Pad","vid":5426,"pid":1819,"bus":"usb",
        "configuration":[{"type":100,"data":[1,3]},{"type":101,"data":[304,305,307,308,310,311,312,313,314,315,316,317,318]},{"type":103,"data":[0,1,9,10]}],
        "abs_info":[st(0),st(1),ab(9),ab(10)]},{"id":1,"command":"delay","duration":4000}]
    def ev(*e): o.append({"id":1,"command":"inject","events":[x for t in e for x in t]+[0,0,0]}); o.append({"id":1,"command":"delay","duration":12})
    for n in range(3):
        for v in (20,60,100,140,180,220,255):
            ev((3,axis,v), *([(1,key,1)] if key and v==140 else []))
        o.append({"id":1,"command":"delay","duration":300})
        for v in (220,180,140,100,60,20,0):
            ev((3,axis,v), *([(1,key,0)] if key and v==100 else []))
        o.append({"id":1,"command":"delay","duration":1200})
    open(name+".json","w").write("".join(json.dumps(x) for x in o))
make("lt-both",10,312); make("lt-axis",10,0); make("rt-both",9,313)
