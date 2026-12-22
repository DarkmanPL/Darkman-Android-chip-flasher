package io.darkman.flash;
import java.io.*;
import java.util.*;
import java.nio.file.Files;
import java.net.*;
import static io.darkman.flash.Firmware.*;

final class Catalog {
    final String chip,title,version,url,hash,name;
    final File file;
    Catalog(File dir,String chip,String title,String version,String url,String hash){
        this.chip=chip;this.title=title;this.version=version;this.url=url;this.hash=hash;
        this.name=url.substring(url.lastIndexOf('/')+1);
        file=new File(dir,hash+".starter");
    }
    public String toString(){return title+" "+version+" · "+Target.model(chip);}
    String exportName(){return title+"-"+version+"-"+name;}
    byte[] verified()throws Exception{
        byte[] d=Files.readAllBytes(file.toPath());
        check(sha(d).equals(hash),"Offline checksum failed. Download the image again.");
        return d;
    }
    byte[] download()throws Exception{
        if(file.exists())try{return verified();}catch(IOException ignored){}
        URLConnection connection=new URL(url).openConnection();
        connection.setConnectTimeout(15000);connection.setReadTimeout(30000);
        byte[] d=load(connection.getInputStream(),8<<20);
        check(sha(d).equals(hash),"Download checksum mismatch");
        File temp=File.createTempFile("download-",".part",file.getParentFile());
        try{
            Files.write(temp.toPath(),d);
            Files.move(temp.toPath(),file.toPath(),java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }finally{temp.delete();}
        return d;
    }
    static List<Catalog> read(File dir,InputStream manifest)throws IOException{
        ArrayList<Catalog> entries=new ArrayList<>();
        HashSet<String> unique=new HashSet<>();
        try(BufferedReader br=new BufferedReader(new InputStreamReader(manifest,"UTF-8"))){
            for(String line;(line=br.readLine())!=null;){
                if(line.trim().isEmpty())continue;
                String[] x=line.split(" ");
                check(x.length==5&&idx(x[2])>=0&&x[1].matches("v?[0-9.]+")&&x[4].matches("[a-f0-9]{64}"),"Invalid release entry");
                String repo=x[0].equals("ESPHome")?"esphome/firmware":x[0].equals("Tasmota")?"arendst/Tasmota":x[0].equals("OpenBeken")?"openshwprojects/OpenBK7231T_App":null;
                check(repo!=null&&(x[3].startsWith("https://github.com/"+repo+"/releases/download/"+x[1]+"/")||
                    (x[0].equals("ESPHome")&&x[3].startsWith("https://firmware.esphome.io/esphome-web/"+x[1]+"/"))),"Invalid source");
                check(unique.add(x[0]+"/"+x[1]+"/"+x[2]),"Duplicate firmware");
                entries.add(new Catalog(dir,x[2],x[0],x[1],x[3],x[4]));
            }
        }
        // Keep versions newest first even when the maintainer appends older rows.
        entries.sort((a,b)->{
            if(!a.title.equals(b.title))return a.title.compareTo(b.title);
            String[] v=a.version.replace("v","").split("\\."),w=b.version.replace("v","").split("\\.");
            for(int i=0;i<Math.min(v.length,w.length);i++){
                int delta=Integer.compare(Integer.parseInt(w[i]),Integer.parseInt(v[i]));
                if(delta!=0)return delta;
            }
            return Integer.compare(w.length,v.length);
        });
        return entries;
    }
}
