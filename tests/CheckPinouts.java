import java.io.*;
import java.util.*;
import java.util.zip.*;
import javax.imageio.ImageIO;

class CheckPinouts {
    public static void main(String[] args) throws Exception {
        try(ZipFile apk=new ZipFile(args[0])){
            if(apk.stream().anyMatch(e->e.getName().contains("\\")))
                throw new IOException("Windows path separator in APK");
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
                        picture.flush();
                    }
                }
            }
            if(!names.containsAll(List.of("ESP32-C3 SUPER MINI","WB3S","CB3S")) ||
                names.size()!=apk.stream().filter(e->e.getName().endsWith(".svg")).count())
                throw new IOException("Incomplete module list");
            System.out.println("Decoded all "+names.size()+" pinouts from the signed APK");
        }
    }
}
