import java.io.*;
import java.util.*;
import java.util.zip.*;
import javax.imageio.ImageIO;

class CheckPinouts {
    static boolean paper(int color){
        return ((color>>16)&255)>=247&&((color>>8)&255)>=247&&(color&255)>=247;
    }
    static String bounds(java.awt.image.BufferedImage pic){
        int w=pic.getWidth(),h=pic.getHeight(),pad=8;
        String full="0,0,"+w+","+h;
        if(!paper(pic.getRGB(pad,pad))||!paper(pic.getRGB(w-pad-1,h-pad-1)))return full;
        int left=w,top=h,right=0,bottom=0;
        for(int y=pad;y<h-pad;y++)for(int x=pad;x<w-pad;x++){
            if(paper(pic.getRGB(x,y)))continue;
            left=Math.min(left,x);right=Math.max(right,x);top=Math.min(top,y);bottom=y;
        }
        if(right<=left||bottom<=top)throw new IllegalArgumentException("Empty diagram");
        int x=Math.max(0,left-12),y=Math.max(0,top-12);
        return x+","+y+","+(Math.min(w,right+13)-x)+","+(Math.min(h,bottom+13)-y);
    }
    public static void main(String[] args) throws Exception {
        if(args[0].equals("--bounds")){
            File assets=new File("app/src/main/assets");
            try(PrintWriter out=new PrintWriter(new File(assets,"viewports.txt"),"UTF-8")){
                for(String line:java.nio.file.Files.readAllLines(new File(assets,"pinouts.txt").toPath())){
                    String[] pair=line.split("\\|");
                    out.println(pair[0]+"|"+bounds(ImageIO.read(new File(assets,"pinouts/"+pair[1]))));
                }
            }
            return;
        }
        try(ZipFile apk=new ZipFile(args[0])){
            if(apk.stream().anyMatch(e->e.getName().contains("\\")))
                throw new IOException("Windows path separator in APK");
            Map<String,String> specs=new HashMap<>(),viewports=new HashMap<>();
            for(String asset:List.of("modules","viewports")){
                try(var in=new BufferedReader(new InputStreamReader(apk.getInputStream(apk.getEntry("assets/"+asset+".txt")),java.nio.charset.StandardCharsets.UTF_8))){
                    for(String line;(line=in.readLine())!=null;){
                        String[] parts=line.split("\\|");
                        boolean info=asset.equals("modules");
                        if(parts.length!=(info?5:2)||Arrays.stream(parts).anyMatch(String::isBlank)||
                            (info?specs:viewports).put(parts[0],parts[1])!=null)throw new IOException(line);
                    }
                }
            }
            Set<String> names=new HashSet<>(),paths=new HashSet<>();
            try(var in=new BufferedReader(new InputStreamReader(apk.getInputStream(apk.getEntry("assets/pinouts.txt"))))){
                for(String line;(line=in.readLine())!=null;){
                    String[] pair=line.split("\\|");
                    if(pair.length!=2||!names.add(pair[0])||!paths.add(pair[1]))throw new IOException(line);
                    var entry=apk.getEntry("assets/pinouts/"+pair[1]);
                    if(entry==null)throw new IOException("Missing image for "+pair[0]);
                    try(var file=apk.getInputStream(entry)){
                        var picture=ImageIO.read(file);
                        if(picture==null||picture.getWidth()<640||picture.getHeight()<120)
                            throw new IOException("Invalid diagram for "+pair[0]);
                        if(!bounds(picture).equals(viewports.get(pair[0])))throw new IOException("Wrong viewport "+pair[0]);
                        picture.flush();
                    }
                }
            }
            if(!specs.keySet().equals(names)||!viewports.keySet().equals(names)||!names.containsAll(List.of("ESP32-C3 SUPER MINI","WB3S","CB3S")) ||
                names.size()!=apk.stream().filter(e->e.getName().endsWith(".svg")).count())
                throw new IOException("Incomplete module list");
            System.out.println("Decoded all "+names.size()+" pinouts from the signed APK");
        }
    }
}
