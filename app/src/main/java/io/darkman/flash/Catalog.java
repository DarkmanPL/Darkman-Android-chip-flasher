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
    static List<Catalog> read(File dir,InputStream starters,InputStream releases)throws IOException{
        ArrayList<Catalog> entries=new ArrayList<>();
        Properties props=new Properties();
        try(InputStream f=starters){props.load(f);}
        for(String id:CHIPS){
            String[] spec=props.getProperty(id).split(" ");
            entries.add(new Catalog(dir,id,"ESPHome",spec[0].split("/")[0],"https://firmware.esphome.io/esphome-web/"+spec[0],spec[1]));
        }
        try(BufferedReader br=new BufferedReader(new InputStreamReader(releases,"UTF-8"))){
            for(String line;(line=br.readLine())!=null;){
                if(line.trim().isEmpty())continue;
                String[] pair=line.split(" "),parts=pair[0].split("/");
                String name=parts[parts.length-1],version=parts[parts.length-2];
                boolean bk=name.startsWith("OpenBK");
                String id=bk?name.split("_")[0].substring(4).toLowerCase(Locale.ROOT):
                    name.equals("tasmota.bin")?"esp8266":name.split("\\.")[0].replace("tasmota","esp");
                check(idx(id)>=0&&pair[1].matches("[a-f0-9]{64}"),"Invalid release entry");
                entries.add(new Catalog(dir,id,bk?"OpenBeken":"Tasmota",version,pair[0],pair[1]));
            }
        }
        return entries;
    }
}
