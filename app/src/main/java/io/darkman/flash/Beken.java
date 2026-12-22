package io.darkman.flash;

import java.io.*;
import java.util.*;
import static io.darkman.flash.Firmware.*;

final class Beken extends Target {
    Beken(Link l){super(l);}
    byte[] exchange(int cmd,byte[] payload,int count,boolean extended,int ms)throws Exception{
        int len=payload.length+1;
        byte[] prefix=extended?bytes(1,224,252,255,244,len,len>>8,cmd):bytes(1,224,252,len,cmd);
        link.send(join(prefix,payload));
        long deadline=until(ms);
        byte[] header=bytes(4,14,extended?255:count+4,1,224,252,extended?244:cmd==0?1:cmd);
        int matched=0;
        while(matched<header.length){
            int b=link.next(deadline);
            matched=b==(header[matched]&255)?matched+1:b==4?1:0;
        }
        if(extended){
            int size=link.next(deadline)|(link.next(deadline)<<8);
            check((size==count+1||cmd==14&&size==count)&&link.next(deadline)==cmd,"Unexpected Beken response");
        }
        byte[] data=new byte[count];
        for(int i=0;i<count;i++)data[i]=(byte)link.next(deadline);
        if(extended||cmd==0)check(data[0]==0,"Beken command failed. Check flash protection and wiring.");
        if(!extended||cmd==14)link.event("Beken reply 0x"+Integer.toHexString(cmd)+" · OK ("+count+" bytes)");
        return data;
    }
    void sync()throws Exception{
        for(int i=0;i<120;i++){
            try{exchange(0,bytes(),1,false,85);return;}
            catch(InterruptedIOException ignored){}
        }
        throw new IOException("No Beken reply. Pulse CEN to GND during connection.");
    }
    void connect()throws Exception{
        sync();
        int crc=~le(exchange(16,words(0,256),4,false,2000),0);
        sync();
        switch(crc){
            case 0xC1ECA871:case 0x4B31E44D:case 0xBA54C1B8:case 0xE5CBC953:
                chip="bk7231t";size=0x200000;source="bootloader profile";return;
            case 0xE14191BA:case 0x9B49BF9C:chip="bk7231n";break;
            case 0xF42F8C32:chip="bk7238";break;
            default:
                byte[] reg=exchange(3,words(0x800000),8,false,1500);
                check(le(reg,0)==0x800000,"Unknown Beken chip");
                int id=le(reg,4);
                check(id==0x7231c||id==0x7238,"Unsupported Beken ID "+Integer.toHexString(id));
                chip=id==0x7238?"bk7238":"bk7231n";
        }
        byte[] mid=exchange(14,words(159),5,true,2000);
        capacity(mid[4]&255);
    }
    byte[] page(int addr)throws Exception{
        byte[] data=exchange(9,words(addr),4101,true,3500);
        check(le(data,1)==addr,"Unexpected read address");
        return Arrays.copyOfRange(data,5,4101);
    }
    byte[] read(int start,int length)throws Exception{
        byte[] result=new byte[length];
        for(int a=0;a<length;a+=4096){
            byte[] d=page(start+a);
            System.arraycopy(d,0,result,a,Math.min(4096,length-a));
            link.report("Reading flash",a+4096,length);
        }
        java.util.zip.CRC32 crc=new java.util.zip.CRC32();
        crc.update(result);
        int end=start+length-(chip.equals("bk7231t")?0:1);
        int reported=~le(exchange(16,words(start,end),4,false,20000),0);
        check((int)crc.getValue()==reported,"Backup CRC mismatch. No changes made.");
        sync();
        return result;
    }
    void readMac(byte[] data,int start){
        int offset=(chip.equals("bk7231n")?0x1d0000:0x1e0000)-start;
        for(int p:new int[]{offset,offset+0x3000}){
            if(p>=0&&p+42<=data.length&&le(data,p)==0x00564c54){
                long n=0;
                for(int i=0;i<6;i++)n=(n<<8)|(data[p+36+i]&255);
                mac=formatMac(n);
            }
            if(!chip.equals("bk7238")||!mac.equals("MAC-unavailable"))break;
        }
    }
    void blank(int addr)throws Exception{
        check(addr>=APP&&addr<END,"Protected partition");
        byte[] reply=exchange(15,join(bytes(32),words(addr)),6,true,4000);
        check(reply[1]==32&&le(reply,2)==addr,"Erase address mismatch");
    }
    void update(byte[] data)throws Exception{
        byte[] empty=new byte[4096];Arrays.fill(empty,(byte)255);
        int n=data==null?END-APP:data.length;
        for(int i=0;i<n;i+=4096){
            int addr=APP+i;
            byte[] block=data==null?empty:Arrays.copyOfRange(data,i,i+4096);
            if(!Arrays.equals(page(addr),block)){
                blank(addr);
                if(!Arrays.equals(block,empty)){
                    byte[] r=exchange(7,join(words(addr),block),5,true,4000);
                    check(le(r,1)==addr,"Write address mismatch");
                }
                check(Arrays.equals(page(addr),block),"Readback failed at 0x"+Integer.toHexString(addr));
            }
            link.report(data==null?"Erasing and checking":"Writing and checking",i+4096,n);
        }
    }
    void erase()throws Exception{update(null);}
    void write(Firmware fw)throws Exception{
        check(fw.offset==APP&&fw.data.length<=END-APP,"Unsafe Beken range");
        update(pad(fw.data,4096));
    }
}
