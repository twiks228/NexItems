import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

class Art {
    static void sprite(String id,String colors,String rows) throws Exception {
        var img=new BufferedImage(16,16,BufferedImage.TYPE_INT_ARGB);
        String[] palette=colors.split(" "), lines=rows.split("/");
        for(int y=0;y<lines.length;y++) {
            String line=lines[y];
            for(int x=0;x<line.length();x++){
                int c=line.charAt(x)-'0';
                if(c>0) img.setRGB(x+(16-line.length())/2,y+(16-lines.length)/2,
                    0xff000000|Integer.parseInt(palette[c-1],16));
            }
        }
        var dir=new File("src/main/resources/textures");
        dir.mkdirs();
        ImageIO.write(img,"png",new File(dir,id+".png"));
    }
    public static void main(String[] args)throws Exception {
        var armor=new BufferedImage(64,32,BufferedImage.TYPE_INT_ARGB);
        for(int y=16;y<32;y++)for(int x=16;x<56;x++){
            int color=(y==20||y==30)?0xffe6aa51:((x+y)%5==0?0xff664191:0xff43296d);
            if(x>=20&&x<28&&y>20){
                int dx=Math.abs(2*x-47),v=dx+Math.abs(2*y-49);
                if(v<9)color=0xffeca854;
                if(v<6)color=0xffcb74ff;
                if(v<3)color=0xffffeaff;
            }
            armor.setRGB(x,y,color);
        }
        new File("src/main/resources/equipment").mkdirs();
        ImageIO.write(armor,"png",new File("src/main/resources/equipment/aegis.png"));
        String tile="1111111111111111/1244432233333321/1433321222222221/1322211234433321/1222111223333221/1111111111111111/1222233321123321/1333234421144321/1244322221133321/1222211111122221/1111111111111111/1233332112344321/1244432112333321/1233332112222221/1222222112222221/1111111111111111";
        sprite("reef","122438 195468 2a98a5 71fbde",tile);
        sprite("azure_ore","282b39 535968 318fc2 83ebff",tile);
        sprite("stool","30172a 653244 bf6444 eeb663",tile);
        sprite("dawnblade","241732 74426a ee8039 ffe4a2 ffffff","0000000000000111/0000000000001451/0000000000014541/0000000000145410/0000000001454100/0000000014541000/0001000145410000/0001311454100000/0001344541000000/0000134410000000/0000123331100000/0001211133100000/0012100011100000/0121000000000000/1410000000000000/1100000000000000");
        sprite("aegis","201438 593797 b85eee ffdd82 ffffff","1441001441/1444114441/1434444341/1234554321/1123443211/0123443210/0123333210/0144444410/0111111110");
        sprite("tide","132650 2353a2 119dcb 44edeb efffff",
            "1111/144331/145544331/1455544331/14554443321/144443333221/133333332221/123334443221/122344554321/12234443221/1223332221/12222221/1111");
        sprite("ember","561e37 ad243d f85724 ffaa22 fff5a0",
            "0000001000000/0000013100000/0000133100000/0000134310100/0101344310310/0131344431331/0133345444331/1233445544331/1234455544321/1234555554321/0123455543210/0012344432100/0001222221000/0000111110000");
        sprite("gale","123d45 167766 27bf83 84f8b5 f5ffed",
            "00000000001111/00000000114551/00000011455541/00000145554431/00001455543110/00014555443310/00145454433100/00144543311000/01445443310000/01354333100000/01533111000000/15311000000000/13100000000000/11000000000000");
        sprite("dusk","281846 5429a4 9650df e38dff fceaff",
            "11/1441/145431/14554331/1455543321/144454433221/134443344321/123334433221/1223443321/12344321/123321/1221/11");
    }
}
