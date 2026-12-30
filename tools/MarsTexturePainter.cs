using System;
using System.IO;
using System.Drawing;
using System.Drawing.Imaging;

namespace Cosmos.Art {
public static class MarsTexturePainter {
    const int Size=256;
    static double Clamp(double a,double lo,double hi) { return Math.Max(lo,Math.Min(hi,a)); }
    static double Lerp(double a,double b,double t) { return a+(b-a)*t; }
    static double Smooth(double t) { t=Clamp(t,0,1); return t*t*(3-2*t); }
    static double Hash(int x,int y,int z,int seed) {
        unchecked { uint h=(uint)(x*374761393+y*668265263+z*2147483647+seed*1274126177);
            h=(h^(h>>13))*1274126177u; h^=h>>16; return h/(double)uint.MaxValue; }
    }
    static double Noise(double x,double y,double z,int seed) {
        int a=(int)Math.Floor(x),b=(int)Math.Floor(y),c=(int)Math.Floor(z);
        double u=Smooth(x-a),v=Smooth(y-b),w=Smooth(z-c);
        return Lerp(Lerp(Lerp(Hash(a,b,c,seed),Hash(a+1,b,c,seed),u),Lerp(Hash(a,b+1,c,seed),Hash(a+1,b+1,c,seed),u),v),
            Lerp(Lerp(Hash(a,b,c+1,seed),Hash(a+1,b,c+1,seed),u),Lerp(Hash(a,b+1,c+1,seed),Hash(a+1,b+1,c+1,seed),u),v),w);
    }
    static Color Mix(Color a,Color b,double t) { t=Clamp(t,0,1); return Color.FromArgb((int)Lerp(a.R,b.R,t),(int)Lerp(a.G,b.G,t),(int)Lerp(a.B,b.B,t)); }
    static Color Shade(Color c,double shade) { return Color.FromArgb((int)Clamp(c.R*shade,0,255),(int)Clamp(c.G*shade,0,255),(int)Clamp(c.B*shade,0,255)); }
    static double Wrap(double a) { while(a>180)a-=360;while(a< -180)a+=360;return a; }
    static double Distance(double lon,double lat,double cx,double cy) { double dx=Wrap(lon-cx)*Math.Cos(cy*Math.PI/180),dy=lat-cy;return Math.Sqrt(dx*dx+dy*dy); }
    static readonly Color Dust=Color.FromArgb(183,112,73), Sand=Color.FromArgb(208,149,101), Rock=Color.FromArgb(123,75,58), Basalt=Color.FromArgb(78,65,59);
    static readonly Color Ice=Color.FromArgb(220,229,226), IceShadow=Color.FromArgb(144,171,177);
    static Color Surface(double x,double y,double z) {
        double lat=Math.Asin(y)*180/Math.PI,lon=Wrap(Math.Atan2(z,x)*180/Math.PI+35);
        double broad=Noise(x*5,y*5,z*5,8),medium=Noise(x*22,y*22,z*22,21),fine=Noise(x*95,y*95,z*95,13);
        double steps=Math.Floor((broad*.60+medium*.30+fine*.10)*15)/15;
        Color color=Mix(Rock,Sand,Clamp((steps-.18)*1.65,0,1));
        if(lat>18) color=Mix(color,Dust,.18);
        double streak=Noise(x*14+y*5,y*16,z*75,91);
        color=Shade(color, .94+Math.Floor(streak*5)*.025);
        double syrtis=Math.Sqrt(Math.Pow(Wrap(lon-70)*.72,2)+Math.Pow(lat-12,2));
        if(syrtis<25+medium*9) color=Mix(color,Basalt,.45*Smooth((34-syrtis)/9));
        double hellas=Distance(lon,lat,70,-43),hr=hellas+(medium-.5)*3;
        if(hr<16) color=Mix(color,Color.FromArgb(208,157,112),.75);
        if(hr>15 && hr<20) color=Shade(color,hr<17?1.15:.85);
        double olympus=Distance(lon,lat,-134,19);
        if(olympus<21) {
            double ring=olympus+(medium-.5)*1.1;
            double terr=Math.Floor(Clamp(1-ring/21,0,1)*9)/9;
            color=Mix(color,Color.FromArgb(158,103,78),.65);
            color=Shade(color,.91+terr*.33);
            double az=Math.Atan2(lat-19,Wrap(lon+134));
            double flow=Math.Sin(az*22+ring*.35)+Noise(x*45,y*45,z*45,117)*.8;
            color=Shade(color,flow>.8?1.07:flow< -.6?.94:1);
            if(ring>18.2&&ring<19.3)color=Shade(color,1.20);
            if(ring>19.3&&ring<20.3)color=Shade(color,.73);
            double crater=Math.Min(Distance(lon,lat,-134.5,19.7),Distance(lon,lat,-132.8,18.5));
            if(crater<3.4)color=Color.FromArgb(126,87,70);
            if(crater<2.5)color=Color.FromArgb(89,65,57);
            if(crater>2.6&&crater<3.5)color=Shade(color,1.28);
        }
        for(int i=0;i<3;i++) {
            double d=Distance(lon,lat,-113+i*6,10-i*11);
            if(d<7.6) { color=Mix(color,Color.FromArgb(157,102,77),.6);color=Shade(color,1+Math.Floor((7.6-d)*2)*.013); }
            if(d<1.5)color=Color.FromArgb(92,66,55);
            else if(d<2.1)color=Shade(color,1.2);
        }
        double along=Wrap(lon+70);
        double valleyLat=-11+2*Math.Sin(along*.095)+.06*along;
        double width=3.1+1.5*Math.Cos(along*.09)+medium*1.3;
        double canyon=Math.Abs(lat-valleyLat);
        if(along> -31&&along<37) {
            double taper=Smooth((along+31)/9)*Smooth((37-along)/12);
            double d=canyon/Math.Max(.01,width*taper);
            for(int k=0;k<4;k++) {
                double branchX=-23+k*13;
                double dx=along-branchX;
                if(dx> -7&&dx<9) {
                    double branchLat=valleyLat+(k%2==0?1:-1)*(dx+7)*.58;
                    d=Math.Min(d,Math.Abs(lat-branchLat)/(1.1*taper+0.02));
                }
            }
            if(d<1.85)color=Mix(color,Color.FromArgb(191,124,86),.55);
            if(d<1.40)color=Color.FromArgb(163,95,65);
            if(d<1.06)color=Color.FromArgb(126,74,55);
            if(d<.75)color=Color.FromArgb(91,58,46);
            if(d<.39)color=Color.FromArgb(68,48,42);
            if(d>.9&&d<1.12&&lat>valleyLat)color=Color.FromArgb(213,145,94);
            if(d<1.85)color=Shade(color,.96+Math.Floor(fine*4)*.025);
        }
        for(int i=0;i<74;i++) {
            double cl=Hash(i,0,0,144)*360-180,ct=Hash(i,1,0,144)*135-72;
            if(lat>35 && i%3!=0)continue;
            double radius=1.1+Hash(i,2,0,144)*4.1;
            double d=Distance(lon,lat,cl,ct)/radius;
            bool landmark=olympus<23||(along> -33&&along<39&&canyon<12);
            if(landmark)continue;
            if(d<1.16&&d>.86)color=Shade(color,lat>ct?1.23:.78);
            if(d<.84)color=Mix(color,Rock,.30);
            if(d>.72&&d<.86)color=Shade(color,.80);
            if(d<.19&&radius>3)color=Shade(color,1.12);
        }
        double boundary=70+(medium-.5)*7+Math.Sin(lon*Math.PI/42)*2;
        double polar=lat>0?lat-boundary:-lat-79-(medium-.5)*5;
        if(polar> -5&&polar<0) color=Mix(color,Color.FromArgb(138,107,86),.44);
        if(polar>0) {
            double radial=90-Math.Abs(lat),theta=Math.Atan2(z,x);
            double trough=Math.Sin(theta*5+radial*.66+medium*.8);
            double layer=Math.Floor((Noise(x*60,y*60,z*60,49)*.6+fine*.4)*5)/5;
            color=Mix(IceShadow,Ice,.47+layer*.53);
            if(trough>.75&&radial>4)color=Mix(IceShadow,Color.FromArgb(116,119,112),.4);
            if(trough>.92&&radial>7)color=Color.FromArgb(117,112,96);
            if(polar<1.6)color=Mix(color,Color.FromArgb(185,168,142),.4);
        } else if(lat>37&&broad>.76&&medium>.67) color=Mix(color,Ice,.52);
        double grain=Hash((int)(x*1200),(int)(y*1200),(int)(z*1200),713);
        return Shade(color,grain<.07?.95:grain>.94?1.04:1);
    }
    static readonly double[,,] Frames = {
        {{1,0,0},{0,1,0},{0,0,1}},{{0,-1,0},{1,0,0},{0,0,1}},
        {{-1,0,0},{0,-1,0},{0,0,1}},{{0,1,0},{-1,0,0},{0,0,1}},
        {{1,0,0},{0,0,1},{0,-1,0}},{{1,0,0},{0,0,-1},{0,1,0}}
    };
    public static void Build(string root) {
        Directory.CreateDirectory(Path.Combine(root,"environment"));Directory.CreateDirectory(Path.Combine(root,"block"));
        string[] names={"top","east","bottom","west","south","north"};
        for(int f=0;f<6;f++)using(var image=new Bitmap(Size,Size)) {
            for(int row=0;row<Size;row++)for(int col=0;col<Size;col++) {
                double u=2*(col+.5)/Size-1,v=1-2*(row+.5)/Size;
                double x=Frames[f,1,0]+u*Frames[f,0,0]+v*Frames[f,2,0];
                double y=Frames[f,1,1]+u*Frames[f,0,1]+v*Frames[f,2,1];
                double z=Frames[f,1,2]+u*Frames[f,0,2]+v*Frames[f,2,2];
                double len=Math.Sqrt(x*x+y*y+z*z);
                image.SetPixel(col,row,Surface(x/len,y/len,z/len));
            }
            image.Save(Path.Combine(root,"environment","mars_"+names[f]+".png"),ImageFormat.Png);
            if(f==5)image.Save(Path.Combine(root,"environment","mars.png"),ImageFormat.Png);
        }
        BuildMaterials(root);
    }
    static int WrapIndex(int value,int period) { return (value % period + period) % period; }
    static Color MaterialColor(string name,int level) {
        level=Math.Max(0,Math.Min(4,level));
        int[,] sand={{172,102,62},{179,108,66},{186,115,72},{193,122,78},{201,131,86}};
        int[,] stone={{120,74,55},{128,79,59},{136,85,64},{144,92,69},{151,98,74}};
        var palette=name=="martian_sand"?sand:stone;
        return Color.FromArgb(palette[level,0],palette[level,1],palette[level,2]);
    }
    public static Color MaterialPixel(string name,int x,int y,int variant) {
        x=WrapIndex(x,16);y=WrapIndex(y,16);
        int seed=name=="martian_sand"?1049:2273;
        if(x==0||x==15||y==0||y==15) {
            int along=(x==0||x==15)?y:x;
            along=Math.Min(along,15-along);
            double edge=Hash(along,7,0,seed);
            int level=edge<.10?0:edge<.30?1:edge<.67?2:edge<.90?3:4;
            return MaterialColor(name,level);
        }
        double grain=Hash(x,y,variant,seed);
        double cluster=Hash(x/2,y/2,variant,seed+59);
        double detail=Hash((x+1)/2,(y+1)/2,variant,seed+83);
        double value=name=="martian_sand"?grain*.72+cluster*.28:cluster*.42+detail*.32+grain*.26;
        int tone;
        if(name=="martian_sand")tone=value<.18?0:value<.35?1:value<.61?2:value<.80?3:4;
        else tone=value<.28?0:value<.40?1:value<.58?2:value<.72?3:4;
        return MaterialColor(name,tone);
    }
    public static void BuildMaterials(string root) {
        Directory.CreateDirectory(Path.Combine(root,"block"));
        foreach(string name in new[]{"martian_sand","martian_stone"})for(int variant=0;variant<4;variant++)using(var image=new Bitmap(16,16)) {
            for(int y=0;y<16;y++)for(int x=0;x<16;x++)image.SetPixel(x,y,MaterialPixel(name,x,y,variant));
            string file=name+(variant==0?"":"_"+(variant+1))+".png";
            image.Save(Path.Combine(root,"block",file),ImageFormat.Png);
        }
    }
}
}
