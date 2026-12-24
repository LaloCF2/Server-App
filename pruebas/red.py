from pyroute2 import IPRoute, NetNS, netns
import sys
ip=IPRoute()
def crea():
    try: ip.link('add',ifname='brn',kind='bridge')
    except Exception as e: print('bridge',e); return
    br=ip.link_lookup(ifname='brn')[0]
    ip.addr('add',index=br,address='10.77.0.1',prefixlen=24,broadcast='10.77.0.255'); ip.link('set',index=br,state='up')
    for i,n in enumerate(['s24','tab','pc']):
        netns.create(n); ip.link('add',ifname='v'+n,kind='veth',peer={'ifname':'p'+n})
        v=ip.link_lookup(ifname='v'+n)[0]; p=ip.link_lookup(ifname='p'+n)[0]
        ip.link('set',index=v,master=br,state='up'); ip.link('set',index=p,net_ns_fd=n)
        with NetNS(n) as x:
            q=x.link_lookup(ifname='p'+n)[0]; x.addr('add',index=q,address=f'10.77.0.{i+2}',prefixlen=24,broadcast='10.77.0.255')
            x.link('set',index=q,state='up'); x.link('set',index=x.link_lookup(ifname='lo')[0],state='up')
            x.route('add',dst='224.0.0.0/4',oif=q); 
    print('red lista')
crea()
