"""Offline pixel art for Keeper. Pillow + numpy. No game images are inputs."""
from pathlib import Path
import random
import sys

ROOT = Path(__file__).parent
sys.path[:0] = [str(ROOT/'tools/pylib'), str(ROOT/'tools/art')]
import numpy as np
from PIL import Image, ImageDraw, ImageFont, ImageFilter, ImageChops

OUT = ROOT/'bridge/res/drawable-xhdpi'
NEAR = Image.Resampling.NEAREST
r = random.Random(376)
rng = np.random.default_rng(304)


def enlarged(im, scale=4):
    return im.resize((im.width*scale, im.height*scale), NEAR)


def save(im, name, scale=4):
    enlarged(im, scale).save(OUT/(name+'.png'), optimize=True)


def grain(w, h, scale):
    small = np.clip(rng.normal(128, 37, (h//scale+1, w//scale+1)), 0, 255)
    return (np.array(Image.fromarray(small.astype('uint8')).resize((w,h), Image.Resampling.BILINEAR), float)-128)/37


def rgb(a):
    return Image.fromarray((np.clip(a, 0, 255)//4*4).astype('uint8'))


def patina(im, strength=5):
    w,h=im.size
    n=grain(w,h,1)+grain(w,h,3)*.75+grain(w,h,7)*.8
    a=rgb(np.array(im.convert('RGB'))+strength*n[:,:,None]*[1,.87,.64])
    if im.mode=='RGBA': a.putalpha(im.getchannel('A'))
    return a


def sprite(rows,palette):
    im=Image.new('RGBA',(max(map(len,rows)),len(rows)))
    draw=ImageDraw.Draw(im)
    for y,row in enumerate(rows):
        for x,c in enumerate(row):
            if c!='.':draw.point((x,y),'#'+palette[c])
    return im


fire = sprite([
    '......a....','.....ba....','.....bc....','..a..bc.a..','..b.bcc.b..',
    '..bbcdc.ba.','.abccdcbb..','.bccddecba.','..bcdeedca.','..acdeedb..','...bcddba..'
],dict(a='941c06',b='ef4808',c='ff8d0a',d='ffdf40',e='ffffce'))


def bricks():
    # Stagger the seams and wrap the first brick so the tile repeats on both screens.
    w,h=192,160
    wall=Image.new('L',(w,h),9)
    d=ImageDraw.Draw(wall)
    for row in range(8):
        y=row*20
        start=-24*(row%2)
        edges=[start]+[start+48*i+r.randint(-5,5) for i in range(1,4)]+[start+w]
        for left,right in zip(edges,edges[1:]):
            shade=r.randint(21,27)
            chip=r.randint(1,3)
            for offset in (0,w):
                a,b=left+offset,right-2+offset
                d.rectangle((a+1,y+2,b-1,y+18),shade)
                d.line((a+chip,y+1,b-2,y+1),shade+8)
                d.line((a,y+2+chip,a,y+16),shade+3)
                d.line((b,y+3,b,y+16),14)
                d.line((a+2,y+18,b-2,y+18),15)
    v=np.array(wall)+grain(w,h,3)*1.4+grain(w,h,1)*.8
    # Shade the bricks like the bronze panel, at roughly half its brightness.
    return rgb(v[:,:,None]*[1.25,1,.5]+[0,0,1])


def plaque(name,kind):
    full=kind=='frame'
    w,h=(90,90) if full else (40,16) if kind=='socket' else (80,25)
    im=Image.new('RGBA',(w,h))
    d=ImageDraw.Draw(im)
    shades={
        'frame':('100c05','ae9151','776635','352407','463a1a','251805','716039','3d3018'),
        'iron':('100c06','947a3b','67532c','41351a'),
        'red':('100905','dc9a47','9b5020','572410'),
        'socket':('8b7138','1a1207','090603','171305')
    }[kind]
    for i,c in enumerate(shades):
        corn=max((9 if full else 3)-i,0)
        x,y=w-1-i,h-1-i
        d.polygon([(i+corn,i),(x-corn,i),(x,i+corn),(x,y-corn),(x-corn,y),(i+corn,y),(i,y-corn),(i,i+corn)],'#'+c)
        if i in (1,2,4,6):
            d.line([(x,i+corn),(x,y-corn),(x-corn,y),(i+corn,y)],'#231706' if kind!='socket' else '#67552d')
    if full:
        for a in [0,1]:
            for b in [0,1]:
                def corner(p,c):
                    d.polygon([(w-1-x if a else x,h-1-y if b else y) for x,y in p],'#'+c)
                corner([(0,21),(0,6),(6,0),(21,0)],'191306')
                corner([(1,18),(1,6),(6,1),(18,1)],'bda05d')
                corner([(2,17),(2,6),(6,2),(17,2)],'644823')
                corner([(4,7),(7,4),(10,7),(7,10)],'1b1005')
                corner([(5,7),(7,5),(9,7),(7,9)],'af4c15')
                corner([(6,7),(7,6),(7,7)],'ffcf46')
    im=patina(im,5 if kind!='socket' else 2)
    im=enlarged(im)
    w,h=im.size
    out=Image.new('RGBA',(w+2,h+2))
    out.paste(im,(1,1))
    d=ImageDraw.Draw(out)
    m=82 if full else 24
    d.line((m,0,w-m,0),'black')
    d.line((0,m,0,h-m),'black')
    d.line((12,h+1,w-12,h+1),'black')
    d.line((w+1,12,w+1,h-12),'black')
    out.save(OUT/(name+'.9.png'))


def candle():
    im=Image.new('RGBA',(51,74))
    y,x=np.indices((74,51))
    light=np.exp(-((x-25)**2+(y-19)**2)/180)
    a=np.zeros((74,51,4),dtype='uint8')
    a[:,:,:3]=[252,141,10]
    a[:,:,3]=(light*203).astype('uint8')
    im=Image.fromarray(a)
    d=ImageDraw.Draw(im)
    for x,y,c in [(15,34,1),(35,38,1),(25,22,2)]:
        w=2*c
        for k,col in enumerate(['#54320f','#956132','#e8be77','#c99751','#ffd890']):
            d.rectangle((x-w+k,y,x+w,y+60-y),col)
        d.ellipse((x-w,y-2,x+w,y+2),'#ffdf83')
        d.line((x,y,x,y-4),'#311608')
        d.line((x-w+1,y,x-w+1,y+10),'#ffe19a')
        d.line((x+1,y,x+1,y+5),'#fff8ba')
        f=fire if c==1 else fire.resize((12,17),NEAR)
        im.alpha_composite(f,(x-f.width//2,y-f.height-2))
    for i in range(6):
        j=10+i*2
        d.line((j,57+i,50-j,57+i),['#ffdb64','#b87926','#462d0b','#775322','#412605','#271803'][i])
    d.polygon([(21,63),(29,63),(25,70)],'#a36722')
    d.line((22,63,25,69),'#ffe482')
    return im.transpose(Image.Transpose.FLIP_LEFT_RIGHT)


def lettering():
    im=Image.new('RGBA',(176,65))
    for word,family,size,rect in [('FOLD TASKBAR','cinzel',45,(27,1,149,14)),('KEEPER','uncialantiqua',135,(3,18,173,60))]:
        font=ImageFont.truetype(str(ROOT/'tools/lettering'/f'{family}.ttf'),size)
        if family=='cinzel':font.set_variation_by_axes([900])
        raw=Image.new('L',(950,225))
        d=ImageDraw.Draw(raw)
        d.text((0,0),word,font=font,fill=255,stroke_width=1 if size>50 else 0)
        x,y,b,z=rect
        m=raw.crop(raw.getbbox()).resize((b-x,z-y),Image.Resampling.LANCZOS).point(lambda a:255 if a>106 else 0)
        mask=Image.new('L',im.size);mask.paste(m,(x,y))
        for s,i,c in [(5,2,'#0a0402'),(3,2,'#5c1004'),(3,0,'#1c0902')]:
            im.paste(c,(0,0,*im.size),ImageChops.offset(mask.filter(ImageFilter.MaxFilter(s)),0,i))
        for i in range(y,z):
            frac=(i-y)/(z-y)
            cols=['#fff7b2','#ffe37b','#edb842','#d68a24','#b4530c','#a73208','#832109']
            im.paste(cols[int(frac*(7 if size>50 else 4))],(0,i,176,i+1),mask.crop((0,i,176,i+1)))
        im.paste('#ffda75',(0,0,*im.size),ImageChops.subtract(mask,ImageChops.offset(mask,1,1)))
    return im


def shizuku_familiar():
    # A tilted ivory familiar peeking over a cut lapis hexagon.
    colors = {
        'k':'100a0b','d':'402434','m':'795040','o':'be7528','g':'f1ab3e',
        'y':'ffdc76','w':'fffbd9','i':'efdfbb','s':'b5a68e','b':'726888',
        'r':'af3221','a':'ff7650','n':'111538','v':'292669','p':'4643a5',
        'l':'686bd6','c':'58caff','h':'c5ffff'
    }
    gem = sprite([
        '....mgggggggggom....',
        '...myyllllllllgom...',
        '...gycllllllllpom...',
        '..myllpppppplppvom..',
        '..gllpppppplpppvpm..',
        '.mylpppppplppppvvom.',
        '.glpppppplppppvvvpm.',
        'mylppppplpppppvvvvom',
        'ogppppplpppppvvvvvoo',
        'movvvvvvvvvvvvvvvvom',
        '.ogvvvvvvvvvvvvvvgm.',
        '.movvvvvvvvvvvvvvom.',
        '..movvvvvvvvvvvvom..',
        '..movvvvvvvvvvvvom..',
        '...movvvvvvvvvvom...',
        '...moovvvvvvvogom...',
        '....mooooooooomm....'
    ], colors)
    cat = sprite([
        '....kk..................',
        '....kyyk................',
        '...kywwyk...............',
        '...kywgiik..............',
        '...kwmroywk.............',
        '...kwdaaiiyyyk..........',
        '..kywmdswwwwigykk....kk.',
        '.kywwiwwwwiiiwwiyykyyyk.',
        '.kwiiwwwwiiiisiiwwwwwyk.',
        'kywwkkkiwiwiisiiwmroiyk.',
        'kwiikhvkwwwwiiisdaaiyk..',
        'kyiskcckiwwiwwimsrmsk...',
        'kyiwbkkbiiwiwwiibmsik...',
        'kiikkwiiikdiiskkkbsik...',
        'kyskkkkiwkmwiskhvkisk...',
        'kyidkwwkkkwiiskcckbsk...',
        'kyiskwikkkkkkibkkbisk...',
        '.kgsikkddkkywkkwiisgk...',
        '..kysikrrrdkwkiissok....',
        '..kgosikrrdkkissbok.....',
        '....kysikkkiissbgk......',
        '.....kogissssbgok.......',
        '.......kmooogmk.........'
    ], colors)
    im=Image.new('RGBA',(24,24))
    im.alpha_composite(gem,(4,0))
    im.alpha_composite(cat,(0,1))
    return im


def glyphs():
    save(shizuku_familiar(),'shizuku',2)
    colors={'k':'100905','g':'65391a','o':'c6781f','y':'ffdf6b','w':'fff8c0','r':'bb2208',
            'a':'ff6021','b':'374056','s':'899898','h':'cbd1bf','e':'8bd65a','l':'396221','p':'582231'}
    art={
        'book':[
            '...gg.....gg...','..oywog.gowyo..','.oyrryoyoyrryo.','.oyrraoyoaaryo.',
            '.oyrraoyoaaryo.','.oyrraoyoaaryo.','.oyrraoyoaaryo.','.oyrraoyoaaryo.',
            '.oyrraoyoaaryo.','.oyooyoyoyooyo.','.oyhhyyoyyhhyo.','.ggggooyookkgg.','.....ggoogg....'],
        'phone':[
            '...ggggggggg...','...oyyyyyyyo...','...oykbbbkoo...','...oybsshboo...',
            '...oybshbboo...','...oybhbbboo...','...oybbbbbgo...','...oybbbbbgo...',
            '...oybbbbbgo...','...oykkkkkgo...','...oyyyooyoo...','...ooggyygoo...','...ggggggggg...'],
        'moon':[
            '......yy.......','....ywoo.......','...ywoo....y...','..ywoo....ywy..',
            '..ywoo.....y...','.ywyo......g...','.ywyog.........','.oyyyog.....yo.',
            '..oyyyoo...yyo.','..goyyyyyyyyo..','...goyyyyyyo...','....gooooog....','......ggg......'],
        'arrow':['...........', 'yyyyyyyyyyy','.oaaaaaaao.','..oaaaaao..','...orrro...','....oro....','.....g.....'],
        'ruby':['.....yy.....','....ywwy....','...ywoaay...','..ywaaaary..','.ywaarrprro.',
                'ywarrrrprrro','yoarrrrprrro','.orrprrprro.','..orpprrro..','...orrpro...','....orro....','.....oo.....'],
        'emerald':['....oyo....','...oywyo...','..oyweelo..','.oyweelleo.','oyweeellllo','oyeeelllllo',
                   'goeelllllg.','.goellllg..','..golllg...','...goog....','....gg.....'],
        'access':['......hhh......','.....hwwwh.....','.....hwwwh.....','......sss......',
                  '.hh.........hh.','.shhhwwwwwhhhs.','..ssshwwwshss..','.....shwhs.....','.....shwhs.....',
                  '.....hhshh.....','....hhs.shh....','...hhs...shh...','..hhs.....shh..','.shs.......shs.']}
    for name,rows in art.items():save(sprite(rows,colors),name)
    for name in ['checked','unchecked']:
        im=Image.new('RGBA',(17,17),'#170e04')
        d=ImageDraw.Draw(im)
        d.line([(0,16),(16,16),(16,0)],'#a38042')
        d.line([(1,15),(15,15),(15,1)],'#6a5128')
        d.line([(0,15),(0,0),(16,0)],'#120a03',2)
        if name=='checked':
            d.line([(3,9),(6,12),(14,3)],'#8c1004',3)
            d.line([(3,8),(6,11),(14,2)],'#fa430a',2)
            d.line([(3,7),(6,10),(13,2)],'#ff9840')
        save(im,name)


if __name__=='__main__':
    field=bricks()
    save(field,'masonry')
    save(lettering(),'wordmark')
    save(candle(),'brazier')
    for name,kind in [('vault','frame'),('iron','iron'),('crimson','red'),('well','socket')]:
        plaque(name,kind)
    glyphs()
    im=Image.new('RGBA',(400,480))
    for y in range(0,im.height,field.height):
        for x in range(0,im.width,field.width):
            im.paste(field,(x,y))
    im.alpha_composite(lettering(),(112,20))
    left=candle()
    im.alpha_composite(left,(70,12))
    im.alpha_composite(left.transpose(Image.Transpose.FLIP_LEFT_RIGHT),(279,12))
    (ROOT/'private').mkdir(exist_ok=True)
    enlarged(im,2).save(ROOT/'private/dungeon.png')
