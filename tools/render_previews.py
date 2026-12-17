#!/usr/bin/env python3
"""Fast DDA software renderer of the real Glencraft world + atlas + HUD."""
import math, os, time
import numpy as np
from PIL import Image, ImageDraw

OUT = "/workspace/glencraft-android-shots"
os.makedirs(OUT, exist_ok=True)

AIR,GRASS,DIRT,STONE,BRICK,WOOD,LEAVES,WATER,SAND,SNOW,CRYSTAL = range(11)
CHUNK=16; HEIGHT=64; WCH=8; SIZE=WCH*CHUNK
TILE=64; COLS=4; ROWS=4; AW=TILE*COLS; AH=TILE*ROWS
SLOTS = dict(GT=0,GS=1,DI=2,ST=3,BR=4,WD=5,LF=6,WT=7,SA=8,SN=9,CR=10,WTOP=11)
FACE_LIGHT=np.array([1.0,0.55,0.80,0.70,0.90,0.65], np.float32)

class Noise:
    def __init__(self, seed): self.seed=seed
    def hashish(self,x,z):
        n = np.int64(x)*374761393 + np.int64(z)*668265263 + np.int64(self.seed)*1274126177
        n = np.int64(n) & np.int64(0xffffffff)
        n = (n ^ (n>>13)) * np.int64(1274126177) & np.int64(0xffffffff)
        n = n ^ (n>>16)
        return float(n & 0x7fffffff) / float(0x7fffffff)
    def value2(self,x,z):
        x0=math.floor(x); z0=math.floor(z)
        fx=x-x0; fz=z-z0; fx=fx*fx*(3-2*fx); fz=fz*fz*(3-2*fz)
        a=self.hashish(x0,z0); b=self.hashish(x0+1,z0); c=self.hashish(x0,z0+1); d=self.hashish(x0+1,z0+1)
        return a+(b-a)*fx + ((c+(d-c)*fx)-(a+(b-a)*fx))*fz
    def fbm(self,x,z,oct=4):
        amp=1; freq=1; s=0; n=0
        for i in range(oct):
            s += self.value2(x*freq,z*freq)*amp; n+=amp; amp*=0.5; freq*=2
        return s/n

def build_world(seed=20261217):
    noise=Noise(seed)
    blocks=np.zeros((HEIGHT,SIZE,SIZE), dtype=np.uint8)
    lochCx=SIZE//2+8; lochCz=SIZE//2+12; waterLevel=28
    xs=np.arange(SIZE); zs=np.arange(SIZE)
    XX,ZZ=np.meshgrid(xs,zs,indexing='xy')
    # slower but clear Python loops for terrain fidelity
    for z in range(SIZE):
        for x in range(SIZE):
            hNoise=noise.fbm(x*0.035,z*0.035,4)
            base=26+hNoise*14
            dx=(x-lochCx)/18.0; dz=(z-lochCz)/14.0
            dist=math.sqrt(dx*dx+dz*dz)
            basin=max(0.0,1.0-dist)**2
            base -= basin*16
            if dist>0.85: base += noise.fbm(x*0.035*0.4+20,z*0.035*0.4+20,2)*3
            h=max(4,min(HEIGHT-6,int(round(base))))
            if dist<1.0:
                bed=waterLevel-2-int(round((1.0-dist)*4))
                if h>bed: h=max(4,bed)
            blocks[:h, z, x]=STONE
            if h-3>0: blocks[max(0,h-3):h, z, x]=DIRT
            if h<=waterLevel+1 and dist<1.25: top=SAND
            elif h>=40: top=SNOW
            else: top=GRASS
            blocks[h, z, x]=top
            if dist<1.0:
                for y in range(h+1, waterLevel+1):
                    blocks[y,z,x]=WATER
    def surfaceY(x,z):
        col=blocks[:,z,x]
        for y in range(HEIGHT-1,-1,-1):
            b=int(col[y])
            if b not in (AIR,WATER,LEAVES): return y
        return 0
    def setb(x,y,z,b):
        if 0<=x<SIZE and 0<=y<HEIGHT and 0<=z<SIZE: blocks[y,z,x]=b
    def getb(x,y,z):
        if 0<=x<SIZE and 0<=y<HEIGHT and 0<=z<SIZE: return int(blocks[y,z,x])
        return AIR
    for z in range(6,SIZE-6,5):
        for x in range(6,SIZE-6,5):
            if noise.value2(x*0.17,z*0.17)<0.62: continue
            dx=(x-lochCx)/18.0; dz=(z-lochCz)/14.0
            if math.sqrt(dx*dx+dz*dz)<1.05: continue
            y=surfaceY(x,z)
            if y<=waterLevel+1 or y>=42 or getb(x,y,z)!=GRASS: continue
            trunkH=4+int(noise.hashish(x,z)*3)
            for t in range(1,trunkH+1): setb(x,y+t,z,WOOD)
            top=y+trunkH
            for ly in range(-1,3):
                r=1 if ly>=1 else 2
                for dz2 in range(-r,r+1):
                    for dx2 in range(-r,r+1):
                        if abs(dx2)==r and abs(dz2)==r: continue
                        setb(x+dx2,top+ly,z+dz2,LEAVES)
            setb(x,top+3,z,LEAVES)
    cottageX=SIZE//2-10; cottageZ=SIZE//2-6
    ground=surfaceY(cottageX,cottageZ)
    w,d,h=5,4,3
    for dz in range(d):
        for dx in range(w): setb(cottageX+dx,ground,cottageZ+dz,STONE)
    for y in range(1,h+1):
        for dz in range(d):
            for dx in range(w):
                edge=dx==0 or dx==w-1 or dz==0 or dz==d-1
                if not edge: continue
                if dz==d-1 and dx==w//2 and y<=2: continue
                if dz==0 and dx==w//2 and y==2: continue
                setb(cottageX+dx,ground+y,cottageZ+dz,BRICK)
    for dz in range(-1,d+1):
        for dx in range(-1,w+1): setb(cottageX+dx,ground+h+1,cottageZ+dz,WOOD)
    setb(cottageX+w-1,ground+h+2,cottageZ,BRICK)
    setb(cottageX+w-1,ground+h+3,cottageZ,BRICK)
    cx=lochCx-14; cz=lochCz-10; cy=surfaceY(cx,cz)+1
    for i in range(5): setb(cx+(i%2), cy+i//2, cz, CRYSTAL)
    for i in range(18):
        px=cottageX+3+i; pz=cottageZ+4+(i//3)
        py=surfaceY(px,pz)
        if py>0: setb(px,py,pz,STONE)
        py2=surfaceY(px,pz+1)
        if py2>0: setb(px,py2,pz+1,STONE)
    spawn=(cottageX+6, surfaceY(cottageX+6,cottageZ+8)+2, cottageZ+8)
    meta=dict(spawn=spawn,loch=(lochCx,lochCz),cottage=(cottageX,ground,cottageZ),waterLevel=waterLevel)
    return blocks, meta

def fbm_tex(x,y,s,oct=4):
    amp=1; freq=1; sm=0; n=0
    for i in range(oct):
        ix=math.floor(x*freq); iy=math.floor(y*freq)
        fx=x*freq-ix; fy=y*freq-iy
        fx=fx*fx*(3-2*fx); fy=fy*fy*(3-2*fy)
        def h(a,b):
            nn=int(a*374761393 + b*668265263 + (s+i*17)*982451653) & 0xffffffff
            nn=(nn^(nn>>13))*1274126177 & 0xffffffff
            return ((nn^(nn>>16))&0x7fffffff)/float(0x7fffffff)
        v00=h(ix,iy); v10=h(ix+1,iy); v01=h(ix,iy+1); v11=h(ix+1,iy+1)
        v=v00+(v10-v00)*fx+(v01-v00)*fy+(v11-v10-v01+v00)*fx*fy
        sm+=v*amp; n+=amp; amp*=0.5; freq*=2
    return sm/n

def gen_atlas():
    arr=np.zeros((AH,AW,4), dtype=np.uint8)
    def blit(slot, gen):
        ox=(slot%COLS)*TILE; oy=(slot//COLS)*TILE
        for y in range(TILE):
            for x in range(TILE):
                c=gen(x,y); arr[oy+y,ox+x]=(min(255,max(0,int(c[0]))),min(255,max(0,int(c[1]))),min(255,max(0,int(c[2]))),min(255,max(0,int(c[3]))))
    blit(0, lambda x,y: (lambda blade,clover: (
        min(255,int(28+blade*40+clover*10)+(20 if clover>0.72 else 0)),
        min(255,int(95+blade*90+clover*25)+(18 if ((x+y*3)%7)==0 else 0)+(10 if clover>0.72 else 0)),
        min(255,int(28+blade*30)+(30 if clover>0.72 else 0)),255))(fbm_tex(x*0.35,y*0.35,11,5), fbm_tex(x*0.9+9,y*0.9,44,3)))
    def grass_side(x,y):
        fringe=(1-y/14) if y<14 else 0
        if fringe>0.05:
            blade=fbm_tex(x*0.4,y*0.5,19,4)
            return (int(30+blade*35), int(90+blade*80+fringe*40), int(25+blade*20),255)
        dirtN=fbm_tex(x*0.2,y*0.2,7,4)
        return (int(78+dirtN*40), int(52+dirtN*28), int(26+dirtN*18),255)
    blit(1, grass_side)
    blit(2, lambda x,y: (lambda n,peb: (int(72+n*50+(20 if peb>0.7 else 0)), int(48+n*30), int(26+n*18),255))(fbm_tex(x*0.25,y*0.25,3,5), fbm_tex(x*0.8,y*0.8,21,2)))
    blit(3, lambda x,y: (lambda n,crack: (max(0,int(105+n*55)-(35 if crack>0.78 else 0)),)*2+(max(0,int(105+n*55)-(35 if crack>0.78 else 0)-6),255))(fbm_tex(x*0.18,y*0.18,55,5), fbm_tex(x*0.55+3,y*0.55,66,3))[:3]+(255,) if False else (
        (lambda base: (base,max(0,base-2),max(0,base-6),255))(int(105+fbm_tex(x*0.18,y*0.18,55,5)*55)-(35 if fbm_tex(x*0.55+3,y*0.55,66,3)>0.78 else 0))))
    def brick(x,y):
        bw,bh=16,8; row=y//bh; ox=(bw//2 if row%2 else 0); bx=(x+ox)%bw; by=y%bh
        var=fbm_tex((x+ox)*0.2,y*0.2,31,3)
        if bx==0 or by==0 or bx==bw-1 or by==bh-1:
            m=int(150+var*20); return (m,m-5,m-10,255)
        r=int(145+var*45); g=int(55+var*25); b=int(42+var*18)
        if bx==1 or by==1: r-=25; g-=15; b-=10
        return (max(0,r),max(0,g),max(0,b),255)
    blit(4, brick)
    blit(5, lambda x,y: (lambda grain,bark: (max(0,int(68+bark*40+grain*12)-(18 if x%5==0 else 0)), max(0,int(42+bark*28+grain*8)-(12 if x%5==0 else 0)), max(0,int(22+bark*16)-(8 if x%5==0 else 0)),255))(math.sin(x*0.55+fbm_tex(x*0.1,y*0.3,8,3)*4), fbm_tex(x*0.3,y*0.15,12,4)))
    blit(6, lambda x,y: (int(18+fbm_tex(x*0.4,y*0.4,77,4)*30), int(70+fbm_tex(x*0.4,y*0.4,77,4)*70+fbm_tex(x*1.2,y*1.2,88,2)*20), int(22+fbm_tex(x*0.4,y*0.4,77,4)*25),255))
    blit(7, lambda x,y: (lambda wave,n: (int(20+wave*25+n*15), int(70+wave*50+n*25), int(140+wave*70+n*40),204))(math.sin(x*0.35+y*0.2)*0.5+0.5, fbm_tex(x*0.25,y*0.25,50,4)))
    blit(8, lambda x,y: (lambda n,wet: (int(190+n*40-wet*30), int(170+n*30-wet*20), int(120+n*25-wet*10),255))(fbm_tex(x*0.3,y*0.3,15,4), fbm_tex(x*0.1+2,y*0.1,16,2)))
    blit(9, lambda x,y: (lambda v: (v,v,min(255,v+5),255))(int(230+fbm_tex(x*0.4,y*0.4,60,3)*25)))
    def crystal(x,y):
        cx=cy=TILE*0.5; dx=(x-cx)/cx; dy=(y-cy)/cy
        ang=math.atan2(dy,dx); facet=abs(math.sin(ang*3)); rad=math.sqrt(dx*dx+dy*dy); glow=max(0,1-rad)
        r=int(120+facet*80+glow*60); g=int(40+facet*40+glow*30); b=int(180+facet*60+glow*50)
        if 0.75<rad<0.95: r=min(255,r+40); g=min(255,g+100); b=255
        return (min(255,max(0,r)),min(255,max(0,g)),min(255,max(0,b)),255)
    blit(10, crystal)
    blit(11, lambda x,y: (lambda d,ring,n: (int(110+ring*40+n*20), int(78+ring*30+n*12), int(40+ring*15),255))(
        math.sqrt((x-32)**2+(y-32)**2), math.sin(math.sqrt((x-32)**2+(y-32)**2)*0.55)*0.5+0.5, fbm_tex(x*0.2,y*0.2,40,3)))
    return arr

def slot_for(bid, face):
    if bid==GRASS: return 0 if face==0 else (2 if face==1 else 1)
    return {DIRT:2,STONE:3,BRICK:4,WOOD:11 if face<=1 else 5,LEAVES:6,WATER:7,SAND:8,SNOW:9,CRYSTAL:10}.get(bid,3)

def sample_atlas(atlas, bid, face, u, v):
    slot=slot_for(bid,face)
    col=slot%COLS; row=slot//COLS
    x=int(col*TILE + max(0,min(TILE-1,u*(TILE-1))))
    y=int(row*TILE + max(0,min(TILE-1,v*(TILE-1))))
    return atlas[y,x]

def filmic_rgb(rgb):
    x=np.maximum(rgb-0.004,0)
    return (x*(6.2*x+0.5))/(x*(6.2*x+1.7)+0.06)

def render(blocks, atlas, eye, yaw_deg, pitch_deg, w=960, h=540, sel=None):
    t0=time.time()
    out=np.zeros((h,w,3), dtype=np.uint8)
    yaw=math.radians(yaw_deg); pitch=math.radians(pitch_deg)
    cy,sy=math.cos(yaw),math.sin(yaw)
    cp,sp=math.cos(pitch),math.sin(pitch)
    forward=np.array([sy*cp, -sp, -cy*cp], np.float64)
    right=np.array([cy, 0.0, sy], np.float64)
    up=np.cross(right, forward); up/= (np.linalg.norm(up)+1e-9)
    # wait: right x forward? camera up should be cross(forward, right) or cross(right, forward)
    up=np.cross(right, forward); n=np.linalg.norm(up); up = up/n if n>1e-9 else np.array([0,1,0.])
    # Actually standard: right = normalize(cross(forward, worldUp)); camUp = cross(right, forward)
    world_up=np.array([0.,1.,0.])
    right=np.cross(forward, world_up); rn=np.linalg.norm(right)
    if rn<1e-6:
        right=np.array([1.,0.,0.])
    else:
        right/=rn
    up=np.cross(right, forward); up/= (np.linalg.norm(up)+1e-9)
    fov=math.radians(70); aspect=w/h; scale=math.tan(fov/2)
    sun=np.array([0.45,0.75,0.35]); sun/=np.linalg.norm(sun)
    sky_top=np.array([0.35,0.62,0.95]); sky_bot=np.array([0.72,0.85,0.95])
    fog_col=np.array([0.70,0.80,0.90])
    warm=np.array([1.15,1.05,0.88]); cool=np.array([0.55,0.62,0.78])
    # clouds
    nse=Noise(99); clouds=[]
    for i in range(16):
        cx=20+nse.hashish(i,1)*(SIZE-40); cz=20+nse.hashish(i,2)*(SIZE-40)
        cy=52+nse.hashish(i,3)*4; ww=3+nse.hashish(i,4)*6; hh=1.2+nse.hashish(i,5)*1.5; dd=3+nse.hashish(i,6)*5
        clouds.append((cx-ww*0.5,cy,cz-dd*0.5,cx+ww*0.5,cy+hh,cz+dd*0.5))

    def sky_color(d):
        d=d/(np.linalg.norm(d)+1e-9)
        hh=max(0,min(1,d[1]*0.5+0.5))**0.85
        col=sky_bot+(sky_top-sky_bot)*hh
        sund=max(0.0, float(np.dot(d,sun)))
        col = col + np.array([1.0,0.92,0.7])*(sund**256)*2.2 + np.array([1.0,0.75,0.4])*(sund**8)*0.35
        return filmic_rgb(col)

    def hit_cloud(o,d):
        best=1e9; ok=False
        for x0,y0,z0,x1,y1,z1 in clouds:
            tmin=0.0; tmax=180.0; hit=True
            for a0,a1,oo,dd in ((x0,x1,o[0],d[0]),(y0,y1,o[1],d[1]),(z0,z1,o[2],d[2])):
                if abs(dd)<1e-8:
                    if oo<a0 or oo>a1: hit=False; break
                else:
                    inv=1.0/dd; t1=(a0-oo)*inv; t2=(a1-oo)*inv
                    if t1>t2: t1,t2=t2,t1
                    tmin=max(tmin,t1); tmax=min(tmax,t2)
                    if tmin>tmax: hit=False; break
            if hit and 0.1<tmin<best:
                best=tmin; ok=True
        return best if ok else None

    # Amanatides & Woo DDA
    max_steps=180
    for j in range(h):
        ny=(1-2*(j+0.5)/h)*scale
        for i in range(w):
            nx=(2*(i+0.5)/w-1)*aspect*scale
            d=forward + right*nx + up*ny
            d=d/(np.linalg.norm(d)+1e-9)
            o=np.array(eye, dtype=np.float64)
            # init DDA
            x,y,z=o
            ix,iy,iz=math.floor(x),math.floor(y),math.floor(z)
            stepX=1 if d[0]>0 else -1
            stepY=1 if d[1]>0 else -1
            stepZ=1 if d[2]>0 else -1
            tDeltaX=abs(1.0/d[0]) if abs(d[0])>1e-12 else 1e12
            tDeltaY=abs(1.0/d[1]) if abs(d[1])>1e-12 else 1e12
            tDeltaZ=abs(1.0/d[2]) if abs(d[2])>1e-12 else 1e12
            tMaxX=((ix+1-x) if stepX>0 else (x-ix))/abs(d[0]) if abs(d[0])>1e-12 else 1e12
            tMaxY=((iy+1-y) if stepY>0 else (y-iy))/abs(d[1]) if abs(d[1])>1e-12 else 1e12
            tMaxZ=((iz+1-z) if stepZ>0 else (z-iz))/abs(d[2]) if abs(d[2])>1e-12 else 1e12
            face=0; t=0.0; hit=False; bid=AIR
            for _ in range(max_steps):
                if iy<0:
                    break
                if iy>=HEIGHT:
                    break
                if 0<=ix<SIZE and 0<=iz<SIZE:
                    bid=int(blocks[iy,iz,ix])
                    if bid!=AIR:
                        hit=True
                        break
                # step
                if tMaxX < tMaxY:
                    if tMaxX < tMaxZ:
                        ix += stepX; t=tMaxX; tMaxX += tDeltaX; face = 3 if stepX>0 else 2
                    else:
                        iz += stepZ; t=tMaxZ; tMaxZ += tDeltaZ; face = 5 if stepZ>0 else 4
                else:
                    if tMaxY < tMaxZ:
                        iy += stepY; t=tMaxY; tMaxY += tDeltaY; face = 1 if stepY>0 else 0
                    else:
                        iz += stepZ; t=tMaxZ; tMaxZ += tDeltaZ; face = 5 if stepZ>0 else 4
                if t>160: break
            if hit:
                hx=o+d*t
                fx=hx[0]-ix; fy=hx[1]-iy; fz=hx[2]-iz
                if face in (0,1): u,v=fx,fz
                elif face in (2,3): u,v=fz,fy
                else: u,v=fx,fy
                tex=sample_atlas(atlas,bid,face,u%1,v%1).astype(np.float64)/255.0
                shade=float(FACE_LIGHT[face])
                # AO sample
                ay = iy+(1 if face==0 else (-1 if face==1 else 0))
                if 0<=ay<HEIGHT:
                    if 0<=ix-1<SIZE and 0<=iz<SIZE and blocks[ay,iz,ix-1] not in (AIR,WATER,LEAVES): shade*=0.78
                hemi=cool+(warm-cool)*shade
                rgb=tex[:3]*hemi*shade
                if bid in (WATER,CRYSTAL):
                    view=-d; H=sun+view; H/= (np.linalg.norm(H)+1e-9)
                    spec=max(0.0, float(np.dot(np.array([0.,1.,0.]), H)))**32
                    rgb = rgb + spec*(0.35 if bid==WATER else 0.55)*warm
                if sel and (ix,iy,iz)==sel:
                    rgb = rgb*0.65 + np.array([0.2,0.2,0.25])
                    if min(fx%1,fy%1,fz%1,1-fx%1,1-fy%1,1-fz%1)<0.045:
                        rgb = np.array([0.02,0.02,0.02])
                fog=min(0.92, 1-math.exp(-0.018*t))
                sc=sky_color(d)
                fogC=fog_col*0.65 + sc*0.35
                rgb = rgb*(1-fog)+fogC*fog
                out[j,i]=(filmic_rgb(rgb)*255).astype(np.uint8)
            else:
                ct=hit_cloud(o,d)
                if ct is not None:
                    c=np.array([0.95,0.97,1.0])*0.92
                    # cool underside approx by view
                    if d[1]<0: c*=0.82
                    fog=min(0.9,1-math.exp(-0.012*ct))
                    sc=sky_color(d)
                    out[j,i]=(filmic_rgb(c*(1-fog)+sc*fog)*255).astype(np.uint8)
                else:
                    out[j,i]=(sky_color(d)*255).astype(np.uint8)
    print(f"render {w}x{h} in {time.time()-t0:.1f}s")
    return Image.fromarray(out, 'RGB')

def draw_hud(img, eye, sel_hot=0):
    w,h=img.size
    draw=ImageDraw.Draw(img, 'RGBA')
    cx,cy=w//2,h//2; cr=max(8,int(min(w,h)*0.012))
    draw.line((cx-cr*2,cy,cx+cr*2,cy), fill=(255,255,255,230), width=2)
    draw.line((cx,cy-cr*2,cx,cy+cr*2), fill=(255,255,255,230), width=2)
    draw.text((int(w*0.03), int(h*0.04)), f"FPS 60  {eye[0]:.0f} {eye[1]:.0f} {eye[2]:.0f}", fill=(255,255,255,255))
    # SOUND UPDATE
    for box,lab in [((w-int(w*0.22), int(h*0.03), w-int(w*0.12), int(h*0.03)+int(h*0.055)),"SOUND"),
                    ((w-int(w*0.11), int(h*0.03), w-int(w*0.02), int(h*0.03)+int(h*0.055)),"UPDATE")]:
        draw.rounded_rectangle(list(box), radius=10, fill=(0,0,0,160), outline=(255,255,255,220))
        draw.text((box[0]+12, box[1]+8), lab, fill=(255,255,255,255))
    # stick
    sr=int(min(w,h)*0.14); scx=sr+int(w*0.04); scy=h-sr-int(h*0.06)
    draw.ellipse([scx-sr,scy-sr,scx+sr,scy+sr], fill=(255,255,255,70), outline=(255,255,255,180))
    draw.ellipse([scx-sr*0.38,scy-sr*0.38,scx+sr*0.38,scy+sr*0.38], fill=(255,255,255,200))
    bw=int(min(w,h)*0.13); bh=int(min(w,h)*0.09); right=w-int(w*0.03); bottom=h-int(h*0.05)
    for rect,lab in [((right-bw,bottom-bh,right,bottom),"PLACE"),
                     ((right-bw*2.15,bottom-bh,right-bw*1.15,bottom),"BREAK"),
                     ((right-bw,bottom-bh*2.25,right,bottom-bh*1.25),"JUMP"),
                     ((right-bw*2.15,bottom-bh*2.25,right-bw*1.15,bottom-bh*1.25),"FLY")]:
        draw.rounded_rectangle(list(rect), radius=12, fill=(0,0,0,150), outline=(255,255,255,220))
        draw.text((rect[0]+18, rect[1]+bh*0.28), lab, fill=(255,255,255,255))
    slot=int(min(w,h)*0.075); gap=int(slot*0.12); total=8*slot+7*gap
    hx=(w-total)//2; hy=h-slot-int(h*0.025)
    colors=[(76,175,80),(121,85,72),(158,158,158),(198,40,40),(109,76,65),(46,125,50),(171,71,188),(245,222,179)]
    for i,c in enumerate(colors):
        x=hx+i*(slot+gap)
        on=(i==sel_hot)
        draw.rounded_rectangle([x,hy,x+slot,hy+slot], radius=8, fill=(255,255,255,200) if on else (0,0,0,120),
                               outline=(255,224,130,255) if on else (255,255,255,200), width=3 if on else 2)
        m=int(slot*0.22)
        draw.rounded_rectangle([x+m,hy+m,x+slot-m,hy+slot-m], radius=6, fill=c+(255,))
    return img

print("Building world...")
blocks, meta = build_world()
print("meta", meta)
print("Building atlas...")
atlas = gen_atlas()
Image.fromarray(atlas, 'RGBA').save(os.path.join(OUT, "atlas-preview.png"))

sx,sy,sz = meta["spawn"]
eye1=(sx+0.5, sy+1.6, sz+0.5)
print("Shot 1 spawn...")
img1=render(blocks, atlas, eye1, 35, -8)
img1=img1.resize((1280,720), Image.Resampling.LANCZOS)
img1=draw_hud(img1.convert('RGBA'), eye1, sel_hot=0).convert('RGB')
img1.save(os.path.join(OUT,"1-spawn.jpg"), quality=92)

lx,lz=meta["loch"]; ly=None
# find overlook height
for y in range(HEIGHT-1,-1,-1):
    if blocks[y, lz-16, lx-18] not in (AIR,WATER,LEAVES):
        ly=y+8; break
if ly is None: ly=40
eye2=(lx-17.5, ly, lz-15.5)
print("Shot 2 loch...")
img2=render(blocks, atlas, eye2, 140, -18)
img2=img2.resize((1280,720), Image.Resampling.LANCZOS)
img2=draw_hud(img2.convert('RGBA'), eye2, sel_hot=0).convert('RGB')
img2.save(os.path.join(OUT,"2-loch-view.jpg"), quality=92)

cx,cg,cz=meta["cottage"]
blocks[cg+1, cz+5, cx+7]=CRYSTAL
blocks[cg+2, cz+5, cx+7]=CRYSTAL
blocks[cg+1, cz+5, cx+8]=BRICK
eye3=(cx+8.5, cg+2.6, cz+6.5)
print("Shot 3 building...")
img3=render(blocks, atlas, eye3, -40, -12, sel=(cx+7,cg+2,cz+5))
img3=img3.resize((1280,720), Image.Resampling.LANCZOS)
img3=draw_hud(img3.convert('RGBA'), eye3, sel_hot=6).convert('RGB')
img3.save(os.path.join(OUT,"3-building.jpg"), quality=92)
print("DONE")
for f in ["1-spawn.jpg","2-loch-view.jpg","3-building.jpg","atlas-preview.png"]:
    p=os.path.join(OUT,f); im=Image.open(p); print(f, im.size, os.path.getsize(p))
