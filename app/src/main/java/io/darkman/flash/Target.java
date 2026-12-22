package io.darkman.flash;

import java.io.*;
import java.util.*;
import static io.darkman.flash.Firmware.*;

abstract class Target {
    interface Link {
        default void event(String msg){}
        void send(byte[] b)throws Exception;
        int next(long deadline)throws Exception;
        void report(String stage,int done,int total);
        byte[] stub(String chip)throws Exception;
    }
    final Link link;
    String chip,mac="MAC-unavailable",psram="Not reported",source="detected";
    int size;
    Target(Link l){link=l;}
    abstract void connect()throws Exception;
    abstract byte[] read(int start,int length)throws Exception;
    abstract void write(Firmware fw)throws Exception;
    abstract void erase()throws Exception;
    static String model(String chip){return chip.toUpperCase(Locale.ROOT).replaceFirst("^ESP32([CS])","ESP32-$1");}
    static String formatMac(long address){
        if(address<=0||address>=0xffffffffffffL||(address&(1L<<40))!=0)return "MAC-unavailable";
        return String.format(Locale.ROOT,"%012X",address);
    }
    static String backupBase(String chip,int start,String mac,java.time.LocalDateTime now){
        return model(chip)+"_"+(start==0?"full":"from-11000")+"_"+mac+"_"+now.format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss",Locale.ROOT));
    }
    static String capacityText(int n){
        return n%1048576==0?n/1048576+" MiB":n/1024+" KiB";
    }
    String description(){
        int ram=SRAM[idx(chip)];
        return model(chip)+"   ·   "+capacityText(size)+" flash ("+source+")\nSRAM  "+(ram==0?"Unknown":ram+" KiB total")+"   ·   PSRAM  "+psram;
    }
    void capacity(int exp)throws Exception{
        check(exp>=19&&exp<=24,"Unknown or unsupported flash capacity");
        size=1<<exp;
    }
    static byte[] bytes(int... values){
        byte[] b=new byte[values.length]; for(int i=0;i<b.length;i++)b[i]=(byte)values[i];return b;
    }
    static byte[] words(int... values){
        byte[] b=new byte[values.length*4];
        for(int i=0;i<b.length;i++)b[i]=(byte)(values[i/4]>>>(8*(i%4)));
        return b;
    }
    static byte[] join(byte[]... parts){
        int n=0;for(byte[] p:parts)n+=p.length;
        byte[] b=new byte[n];int i=0;
        for(byte[] p:parts){System.arraycopy(p,0,b,i,p.length);i+=p.length;}return b;
    }
    static long until(int ms){return System.nanoTime()/1000000+ms;}
    static byte[] pad(byte[] d,int block){
        int n=(d.length+block-1)/block*block;
        byte[] b=Arrays.copyOf(d,n);Arrays.fill(b,d.length,n,(byte)255);return b;
    }
}
