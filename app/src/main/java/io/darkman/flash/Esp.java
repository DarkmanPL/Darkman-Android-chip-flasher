package io.darkman.flash;

import java.io.*;
import java.util.*;
import java.security.MessageDigest;
import org.json.JSONObject;
import java.nio.charset.StandardCharsets;
import static io.darkman.flash.Firmware.*;

final class Esp extends Target {
    Esp(Link link){super(link);}
    static byte[] slip(byte[] data){
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        out.write(192);
        for(byte v:data){
            int b=v&255;
            if(b==192||b==219){out.write(219);out.write(b==192?220:221);}
            else out.write(b);
        }
        out.write(192);return out.toByteArray();
    }
    byte[] frame(long deadline)throws Exception{
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        boolean started=false;
        while(out.size()<32768){
            int b=link.next(deadline);
            if(b==192){
                if(out.size()>0)return out.toByteArray();
                started=true;continue;
            }
            if(!started)continue;
            if(b==219){
                int c=link.next(deadline);
                check(c==220||c==221,"Invalid SLIP escape");b=c==220?192:219;
            }
            out.write(b);
        }
        throw new IOException("Oversized ESP response");
    }
    byte[] command(int op,byte[] payload,int crc,int timeout)throws Exception{
        link.send(slip(join(bytes(0,op,payload.length,payload.length>>8),words(crc),payload)));
        long limit=until(timeout);
        while(true){
            byte[] d=frame(limit);
            if(d.length<10||d[0]!=1||(d[1]&255)!=op)continue;
            check((le(d,2)&65535)==d.length-8,"Incomplete reply");
            int status=op==20?d.length-4:8;
            check(d[status]==0,"ESP command 0x"+Integer.toHexString(op)+" rejected");
            if(op==8||op==20||op==6||op==2||op==4||op==208||op==210)
                link.event("ESP reply 0x"+Integer.toHexString(op)+" · OK ("+d.length+" bytes)");
            return d;
        }
    }
    byte[] cmd(int op,int... args)throws Exception{return command(op,words(args),0,op==208?120000:6000);}
    int reg(int addr)throws Exception{return le(cmd(10,addr),4);}
    void set(int addr,int data)throws Exception{cmd(9,addr,data,-1,0);}
    void block(int op,int seq,byte[] data)throws Exception{
        int crc=239;for(byte b:data)crc^=b&255;
        command(op,join(words(data.length,seq,0,0),data),crc,10000);
    }
    void sync()throws Exception{
        byte[] s=new byte[36];Arrays.fill(s,(byte)85);System.arraycopy(bytes(7,7,18,32),0,s,0,4);
        for(int i=0;i<30;i++){
            try{command(8,s,0,300);return;}catch(InterruptedIOException ignored){}
        }
        throw new IOException("No ESP reply. Hold BOOT, pulse RESET, then release BOOT.");
    }
    void connect()throws Exception{
        sync();
        int magic=reg(0x40001000);
        switch(magic){
            case 0xfff0c101:chip="esp8266";break;
            case 0x00f01d83:chip="esp32";break;
            case 0x7c6:chip="esp32s2";break;
            default:
                byte[] info=cmd(20);
                check(info.length>=32,"Unsupported ESP ROM");
                int id=le(info,20);
                for(int i=3;i<IDS.length;i++)if(IDS[i]==id)chip=CHIPS[i];
                check(chip!=null,"Unsupported ESP chip ID "+id);
                check((le(info,8)&1)==0 && Integer.bitCount(info[12]&255)%2==0,"Protected ESP is unsupported");
        }
        if(chip.equals("esp32")){
            check((reg(0x3ff5a018)&48)==0&&Integer.bitCount(reg(0x3ff5a000)&0x07f00000)%2==0,"Protected ESP is unsupported");
        }
        if(chip.equals("esp32s2")){
            check((reg(0x3f41a038)&0x100000)==0&&Integer.bitCount(reg(0x3f41a034)&0x1c0000)%2==0,"Protected ESP is unsupported");
            int cap=reg(0x3f41a050)>>>28;
            if(cap==1||cap==2)psram=(2*cap)+" MiB embedded";
        }
        if(chip.equals("esp32s3")){
            int p=((reg(0x60007054)>>>3)&3)|((reg(0x60007058)>>>17)&4);
            if(p>0&&p<=4)psram=new int[]{0,8,2,16,4}[p]+" MiB embedded";
        }
        if(chip.equals("esp32c3"))psram="N/A";
        if(chip.equals("esp8266")){
            int a=reg(0x3ff00050),b=reg(0x3ff00054),oui=reg(0x3ff0005c)&0xffffff;
            if(oui==0)oui=((b>>>16)&255)==0?0x18fe34:((b>>>16)&255)==1?0xacd074:0;
            if(oui!=0)mac=formatMac(((long)oui<<24)|((b&65535)<<8)|(a>>>24));
        }else{
            int base=new int[]{0,0x3ff5a004,0x3f41a044,0x60007044,0x60008844,0x600b0844}[idx(chip)];
            mac=formatMac((reg(base)&0xffffffffL)|((reg(base+4)&65535L)<<32));
        }
        JSONObject stub=new JSONObject(new String(link.stub(chip),StandardCharsets.UTF_8));
        for(String section:new String[]{"text","data"}){
            byte[] mem=Base64.getDecoder().decode(stub.getString(section));
            if(mem.length==0)continue;
            cmd(5,mem.length,(mem.length+1023)/1024,1024,stub.getInt(section+"_start"));
            for(int i=0;i<mem.length;i+=1024)block(7,i/1024,Arrays.copyOfRange(mem,i,Math.min(i+1024,mem.length)));
        }
        cmd(6,0,stub.getInt("entry"));
        check(Arrays.equals(frame(until(4000)),bytes(79,72,65,73)),"RAM loader did not start");
        if(!chip.equals("esp8266"))cmd(13,0);
        link.event("RAM loader ready · reading flash ID");
        int mid=flashId();
        capacity((mid>>>16)&255);
        cmd(11,0,size,65536,4096,256,65535);
    }
    int flashId()throws Exception{
        int k=idx(chip);
        int base=new int[]{0x60000200,0x3ff42000,0x3f402000,0x60002000,0x60002000,0x60003000}[k];
        int user=base+(k<2?28:24),w=base+(k==0?64:k==1?128:88);
        int len=k==0?user+4:base+(k==1?44:40);
        int old=reg(user),old2=reg(user+8),oldLen=reg(len);
        try{
            set(len,k==0?23<<8:23);
            set(user,0x90000000);set(user+8,0x7000009f);set(w,0);
            set(base,1<<18);
            for(int i=0;i<10;i++)if((reg(base)&(1<<18))==0)return reg(w);
            throw new IOException("Flash identification timed out");
        }finally{set(user,old);set(user+8,old2);set(len,oldLen);}
    }
    byte[] read(int start,int length)throws Exception{
        cmd(210,start,length,4096,1);
        byte[] out=new byte[length];
        for(int i=0;i<length;){
            byte[] part=frame(until(5500));
            check(part.length==Math.min(4096,length-i),"Incorrect read length");
            System.arraycopy(part,0,out,i,part.length);i+=part.length;
            link.send(slip(words(i)));link.report("Reading flash",i,length);
        }
        check(Arrays.equals(frame(until(5000)),MessageDigest.getInstance("MD5").digest(out)),"UART digest mismatch");
        return out;
    }
    void erase()throws Exception{
        link.report("Erasing flash",0,0);cmd(208);
        for(byte b:read(0,size))check(b==-1,"Erase verification failed");
    }
    void write(Firmware fw)throws Exception{
        byte[] data=pad(fw.data,4096);
        check(fw.offset==0&&data.length<=size,"Invalid ESP flash range");
        cmd(2,data.length,data.length/4096,4096,0);
        for(int i=0;i<data.length;i+=4096){
            block(3,i/4096,Arrays.copyOfRange(data,i,i+4096));
            link.report("Programming",i+4096,data.length);
        }
        cmd(4,1);
        check(Arrays.equals(data,read(0,data.length)),"Readback does not match");
    }
}
