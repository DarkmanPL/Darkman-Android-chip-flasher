package io.darkman.flash;
import java.util.*;
import java.nio.file.*;
import java.io.*;
import static io.darkman.flash.Firmware.*;
import static io.darkman.flash.Target.*;

class Checks {
    static class Fake implements Link{
        ArrayDeque<Integer> rx=new ArrayDeque<>();
        byte[] page=new byte[4096];
        int writes;
        void feed(byte[] b){for(byte v:b)rx.add(v&255);}
        public void send(byte[] b)throws Exception{
            if(b[0]==(byte)192){
                if(b[2]==(byte)210){
                    feed(Esp.slip(bytes(1,210,2,0,0,0,0,0,0,0)));
                    feed(Esp.slip(page));
                    feed(Esp.slip(java.security.MessageDigest.getInstance("MD5").digest(page)));
                }else check(Arrays.equals(b,Esp.slip(words(4096))),"Missing ACK");
                return;
            }
            if(b[3]!=-1){
                if(b[4]==0)feed(bytes(4,14,5,1,224,252,1,0));
                else{
                    java.util.zip.CRC32 crc=new java.util.zip.CRC32();crc.update(page);
                    feed(join(bytes(4,14,8,1,224,252,16),words(~(le(b,5)==0?0xe14191ba:(int)crc.getValue()))));
                }
                return;
            }
            int op=b[7],addr=le(b,op==15?9:8);
            byte[] out;
            if(op==14)out=bytes(0,159,239,64,21);
            else{
                check(addr==APP,"Unsafe address");
                if(op==15)Arrays.fill(page,(byte)255);
                if(op==7){page=Arrays.copyOfRange(b,12,b.length);writes++;}
                out=join(op==15?bytes(0,32):bytes(0),words(addr),op==9?page:bytes());
            }
            feed(join(bytes(4,14,255,1,224,252,244,out.length+1,(out.length+1)>>8,op),out));
        }
        public int next(long deadline)throws Exception{if(rx.isEmpty())throw new IOException("Missing response");return rx.remove();}
        public void report(String stage,int done,int total){}
        public byte[] stub(String chip){return null;}
    }
    static void reject(String chip,byte[] image)throws Exception{
        try{parse(chip,4<<20,"broken.bin",image);throw new AssertionError("Invalid image accepted");}
        catch(IOException expected){}
    }
    public static void main(String[] args)throws Exception{
        List<Catalog> catalog=Catalog.read(new File(".build"),new FileInputStream("app/src/main/assets/firmware.txt"));
        check(catalog.size()>=66,"Missing firmware");
        Map<String,Catalog> latest=new LinkedHashMap<>();
        for(Catalog c:catalog)latest.putIfAbsent(c.title+"/"+c.chip,c);
        check(latest.size()==18,"Missing target");
        check(latest.get("ESPHome/esp32").version.equals("26.11.1"),"Numeric release order");
        check(latest.get("OpenBeken/bk7231n").version.equals("1.18.329"),"OpenBeken order");
        for(String chip:CHIPS){
            boolean bk=chip.startsWith("bk");
            Catalog item=latest.get("ESPHome/"+chip);
            byte[] d=Files.readAllBytes(Paths.get(".build/history",item.hash));
            Firmware f=parse(chip,bk?2<<20:4<<20,"starter",d);
            check(f.offset==(bk?APP:0),"Bad destination");
            System.out.printf("%s 0x%x %d bytes OK%n",chip,f.offset,f.data.length);
            reject(bk?chip.equals("bk7231n")?"bk7231t":"bk7231n":chip.equals("esp32")?"esp32c3":"esp32",d);
            reject(chip,Arrays.copyOf(d,100));
            if(bk){d[508]=0;reject(chip,d);}
            else{d[chip.equals("esp8266")?24:66000]^=1;reject(chip,d);}
        }
        for(Catalog c:catalog){
            byte[] d=Files.readAllBytes(Paths.get(".build/history",c.hash));
            check(sha(d).equals(c.hash),"Release mismatch");
            parse(c.chip,c.chip.startsWith("bk")?2<<20:4<<20,c.name,d);
            System.out.println(c+" OK");
        }
        check(backupBase("esp32c3",0,"MAC-unavailable",java.time.LocalDateTime.of(2026,1,1,0,9,7)).equals("ESP32-C3_full_MAC-unavailable_2026-01-01_00-09-07"),"Backup formatting");
        check(Filesafe.name("My lab backup.bin").equals("My_lab_backup.bin"),"Rename");
        check(Filesafe.originalMac("chip_full_XXXXXXXXXXXX_2026-01-01_00-00.bin").equals("MAC-unavailable"),"Missing MAC");
        for(String bad:new String[]{"../hidden","/path","aux","x\\y","a..b","",":test"}){
            try{Filesafe.name(bad);throw new AssertionError("Unsafe filename");}catch(IOException expected){}
        }
        class Lines implements Boot.Lines {
            StringBuilder seq=new StringBuilder();
            public void dtr(boolean v){seq.append(v?"D":"d");}
            public void rts(boolean v){seq.append(v?"R":"r");}
            public void waitMs(int ms){}
        }
        Lines classic=new Lines(),nativeUsb=new Lines();
        Boot.enter(classic,false);Boot.enter(nativeUsb,true);
        check(classic.seq.toString().equals("dRDrd")&&nativeUsb.seq.toString().equals("rdDrRdRdr"),"Boot sequence");
        byte[] factory=new byte[131072];
        Arrays.fill(factory,(byte)255);
        byte[] records="{\"rl2_pin\":26,\"bt2_pin\":\"GPIO_6\",\"netled_pin\":9,\"cf1_pin\":7,\"buzzer_io\":8,\"bt3_pin\":255}".getBytes();
        System.arraycopy(records,0,factory,65533,records.length);
        String parsed=pins(factory);
        check(parsed.contains("P26  →  Relay  ·  CH 2")&&parsed.contains("P6  →  Button")&&parsed.contains("Wi-Fi LED")&&parsed.contains("Meter CF1")&&parsed.contains("Buzzer")&&!parsed.contains("P255"),"Tuya record in binary");
        check(pins("{\\\"rl1_pin\\\":24}".getBytes()).contains("P24"),"Escaped configuration");
        check(pins("{\"led2\":{\"pin\":12}}".getBytes()).contains("P12  →  LED"),"Nested GPIO");
        check(pins("i2c_scl_pin=14".getBytes(java.nio.charset.StandardCharsets.UTF_16LE)).contains("P14"),"Wide config");
        check(!pins("rl1_pin=128;bt2_pin=4x;led_pin=-1".getBytes()).contains("→"),"Bad values");
        String report=pins("{\"rl1_pin\": 26,\"bt1_pin\":\"P6\",\"wifi_password\":\"private\"}".getBytes());
        check(report.contains("P26")&&report.contains("P6")&&!report.contains("private"),"Pins");
        byte[] cfg=new byte[3584];cfg[0]=67;cfg[1]=70;cfg[2]=71;cfg[4]=4;cfg[0x33e+7]=1;cfg[0x35e+7]=3;
        cfg[3]=cfgChecksum(cfg,0,cfg.length);
        check(pins(cfg).contains("P7  →  Relay  ·  CH 3"),"Binary CFG");
        cfg[3]^=1;check(!pins(cfg).contains("Relay"),"Invalid CFG");
        Fake fake=new Fake();
        Beken bk=new Beken(fake);bk.connect();check(bk.chip.equals("bk7231n")&&bk.size==2097152,"Identity");
        byte[] data=new byte[4000];new Random(104).nextBytes(data);
        bk.write(new Firmware(APP,data));
        bk.write(new Firmware(APP,data));
        check(fake.writes==1 && Arrays.equals(pad(data,4096),bk.read(APP,4096)),"Write and verify");
        try{bk.blank(0);throw new AssertionError();}catch(IOException expected){}
        byte[] test=bytes(0,192,219,3,234);
        fake.feed(Esp.slip(test));
        Esp esp=new Esp(fake);
        check(Arrays.equals(test,esp.frame(until(500))),"SLIP");
        check(Arrays.equals(esp.read(0,4096),fake.page),"ESP read");
        System.out.println("Image guards, GPIO, binary CFG, Beken UART, ESP SLIP and read simulations passed.");
    }
}
