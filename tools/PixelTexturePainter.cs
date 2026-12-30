using System;
using System.IO;
using System.Drawing;
using System.Drawing.Imaging;

namespace Cosmos.Art {
public static class PixelTexturePainter {
    const int Size = 256;
    static readonly string[] FaceNames = {"top", "east", "bottom", "west", "south", "north"};
    static readonly int[,] East = {{1,0,0},{0,-1,0},{-1,0,0},{0,1,0},{1,0,0},{1,0,0}};
    static readonly int[,] Up = {{0,1,0},{1,0,0},{0,-1,0},{-1,0,0},{0,0,1},{0,0,-1}};
    static readonly int[,] North = {{0,0,1},{0,0,1},{0,0,1},{0,0,1},{0,-1,0},{0,1,0}};

    static Color[] Palette(params string[] colors) {
        var result = new Color[colors.Length];
        for(int i=0;i<colors.Length;i++) result[i]=ColorTranslator.FromHtml(colors[i]);
        return result;
    }
    static readonly Color[] Grass = Palette("#527E36","#608D3E","#6C9947","#78A44F","#83AC57","#90B45F");
    static readonly Color[] Meadow = Palette("#779744","#85A24D","#91AE55","#9AB65D","#A6BF68");
    static readonly Color[] Forest = Palette("#284F2B","#315E31","#3E7139","#4A8240","#598F47","#689B4E");
    static readonly Color[] Sand = Palette("#AF995E","#C0AA6D","#CFBA7D","#DBC88C","#E4D49A");
    static readonly Color[] Stone = Palette("#666A64","#777A70","#898B7F","#999B8D","#ACAD9D");
    static readonly Color[] Snow = Palette("#A8BEC4","#C2D2D1","#D9E3DD","#E8EDE3","#F3F2E7");
    static readonly Color[] Tundra = Palette("#78866B","#89957C","#9DA78C","#ACB79E","#C0C9B5");
    static readonly Color[] DeepWater = Palette("#163E70","#174576","#194B7D","#1A5184","#20598C");
    static readonly Color[] Water = Palette("#205A8E","#226197","#286A9F","#2C71A7","#3279AC");
    static readonly Color[] Shallow = Palette("#3186AC","#3A91B2","#469DB9","#55A8BB","#64B2BE");

    static uint Hash(int x,int y,int z,int salt) {
        unchecked {
            uint h=(uint)(x*374761393+y*668265263+z*2147483647+salt*1274126177);
            h=(h^(h>>13))*1274126177u; return h^(h>>16);
        }
    }
    static double Smooth(double t) {return t*t*(3-2*t);}
    static double Lerp(double a,double b,double t) {return a+(b-a)*t;}
    static double Noise(double x,double y,double z,int salt) {
        int ix=(int)Math.Floor(x),iy=(int)Math.Floor(y),iz=(int)Math.Floor(z);
        double fx=Smooth(x-ix),fy=Smooth(y-iy),fz=Smooth(z-iz);
        double a=Lerp(Hash(ix,iy,iz,salt)/4294967295.0,Hash(ix+1,iy,iz,salt)/4294967295.0,fx);
        double b=Lerp(Hash(ix,iy+1,iz,salt)/4294967295.0,Hash(ix+1,iy+1,iz,salt)/4294967295.0,fx);
        double c=Lerp(Hash(ix,iy,iz+1,salt)/4294967295.0,Hash(ix+1,iy,iz+1,salt)/4294967295.0,fx);
        double d=Lerp(Hash(ix,iy+1,iz+1,salt)/4294967295.0,Hash(ix+1,iy+1,iz+1,salt)/4294967295.0,fx);
        return Lerp(Lerp(a,b,fy),Lerp(c,d,fy),fz);
    }
    static double Field(double x,double y,double z,int salt) {
        return Noise(x*1.65+4.3,y*1.65-2.1,z*1.65+8.7,salt)*0.52
            +Noise(x*4.6,y*4.6,z*4.6,salt+13)*0.29
            +Noise(x*13.4,y*13.4,z*13.4,salt+41)*0.13
            +Noise(x*34,y*34,z*34,salt+67)*0.06;
    }
    static void Position(int face,int x,int y,out double px,out double py,out double pz) {
        double u=2*(x+0.5)/Size-1, v=1-2*(y+0.5)/Size;
        px=Up[face,0]+East[face,0]*u+North[face,0]*v;
        py=Up[face,1]+East[face,1]*u+North[face,1]*v;
        pz=Up[face,2]+East[face,2]*u+North[face,2]*v;
    }
    static Color Pick(Color[] palette,int grain,double broad=0.5) {
        int i=(int)(broad*(palette.Length-2))+(grain&1);
        return palette[Math.Max(0,Math.Min(palette.Length-1,i))];
    }
    static Color Shift(Color color,int amount) {
        return Color.FromArgb(Math.Clamp(color.R+amount,0,255),Math.Clamp(color.G+amount,0,255),Math.Clamp(color.B+amount,0,255));
    }
    static Color EarthPixel(int face,int x,int y) {
        double px,py,pz; Position(face,x,y,out px,out py,out pz);
        double height=Field(px,py,pz,1207);
        double humidity=Field(px+6.7,py-3.2,pz+1.1,91);
        double climate=Field(px-4.1,py+7.2,pz-3.6,551);
        double latitude=Math.Abs(pz)/Math.Sqrt(px*px+py*py+pz*pz);
        double patch=Noise(px*45,py*45,pz*45,390);
        int grain=(int)(Hash(x,y,face,73)&255);
        double shoreline=0.495;
        Color color;
        if(height<shoreline) {
            double depth=shoreline-height;
            var palette=depth<0.018?Shallow:depth<0.085?Water:DeepWater;
            color=Pick(palette,grain,0.28+patch*0.55);
            uint wave=Hash(x/7,y/5,face,31);
            if((wave&15)<3 && y%5==(int)((wave>>8)%5) && x%7<3) color=Shift(color,7);
            if(latitude>0.90 && height>shoreline-0.10) color=Pick(Snow,grain,0.48+patch*0.36);
            return color;
        }
        double elevation=height-shoreline;
        bool mountains=elevation>0.12 || (elevation>0.057 && climate<0.40);
        bool snow=latitude>0.86 || (mountains && (latitude>0.61 || elevation>0.205));
        bool desert=latitude<0.68 && climate>0.58 && humidity<0.56;
        bool forest=humidity>0.49 && !desert && !mountains && latitude<0.78;
        if(elevation<0.012 && !snow) color=Pick(Sand,grain,0.44+patch*0.44);
        else if(snow) color=Pick(Snow,grain,0.38+patch*0.50);
        else if(mountains) {
            color=Pick(Stone,grain,0.28+patch*0.55);
            int terrace=(int)Math.Floor(elevation*140);
            if(terrace%4==0) color=Shift(color,-13);
            else if(terrace%4==1) color=Shift(color,8);
        }
        else if(latitude>0.77) color=Pick(Tundra,grain,0.3+patch*0.5);
        else if(desert) {
            color=Pick(Sand,grain,0.30+patch*0.50);
            if(((x+y/3)/5)%7==0) color=Shift(color,-7);
        }
        else color=Pick(humidity<0.40?Meadow:Grass,grain,0.24+patch*0.56);

        if(forest) {
            uint tree=Hash(x/8,y/8,face,800);
            int cx=1+(int)((tree>>4)%6),cy=1+(int)((tree>>9)%6);
            int dx=x%8-cx,dy=y%8-cy;
            int edge=Math.Max(Math.Abs(dx),Math.Abs(dy));
            int crown=2+(int)((tree>>15)&1);
            if(edge<=crown && (tree&7)!=0) {
                int index=edge==crown?1:dx+dy<0?4:2;
                index=Math.Clamp(index+(grain%3==0?1:0),0,Forest.Length-1);
                color=Forest[index];
            }
        }
        if(!mountains && !snow && !desert && (grain&63)==0) color=Shift(color,-11);
        if((grain&31)==5 && !(forest)) color=Shift(color,6);
        return color;
    }

    public static void Build(string textures) {
        Directory.CreateDirectory(Path.Combine(textures,"environment"));
        for(int face=0;face<6;face++) {
            using(var earth=new Bitmap(Size,Size)) {
                for(int y=0;y<Size;y++)for(int x=0;x<Size;x++)earth.SetPixel(x,y,EarthPixel(face,x,y));
                earth.Save(Path.Combine(textures,"environment","earth_"+FaceNames[face]+".png"),ImageFormat.Png);
                if(face==0)earth.Save(Path.Combine(textures,"environment","earth.png"),ImageFormat.Png);
            }
        }
        using(var sun=new Bitmap(32,32)) {
            var colors=Palette("#F4B94F","#FBCD66","#FFDC7D","#FFE99D","#FFF2B5");
            for(int y=0;y<32;y++)for(int x=0;x<32;x++){
                int grain=(int)(Hash(x/2,y/2,0,700)%3);
                int edge=Math.Min(Math.Min(x,31-x),Math.Min(y,31-y));
                int i=edge<2?0:edge<4?1:2+grain;
                sun.SetPixel(x,y,colors[i]);
            }
            sun.Save(Path.Combine(textures,"environment","sun.png"),ImageFormat.Png);
        }
    }
}
}
