package io.darkman.flash;

import android.hardware.usb.*;
import com.hoho.android.usbserial.driver.*;
import java.util.*;
import java.io.*;
import java.nio.file.*;
import static io.darkman.flash.Firmware.*;

final class Extended {
    static final String[] CHOICES={
        "Espressif · ESP8266 / ESP32","Beken · automatic N / T / 7238",
        "ALIM3801 · ALi M3801",
        "BK7231M","BK7231N · T2 / T34 / BL2028N","BK7231T","BK7231U","BK7236 · T3",
        "BK7238 · T1","BK7239N","BK7252","BK7252N · T4","BK7258 · T5",
        "BekenSPI · CH341A","GenericSPI · CH341A",
        "BL602","BL616 · BL618","BL702","ECR6600","TR6260","GD32VW553",
        "LN882H","LN8825","RDA5981","RTL8196C · router","RTL8710B · AmebaZ",
        "RTL8720D · RTL8720DN / AmebaD","RTL87X0C · AmebaZ2","RTL8721DA · AmebaDp",
        "RTL8720E · AmebaLite","W600 · write / erase only","W800 · W803",
        "XR806","XR809","XR872 · XF16"
    };
    static String id(int index){return CHOICES[index].split(" ")[0];}
    static boolean spi(int index){return id(index).endsWith("SPI");}
    static final String DIGEST="c57dd86c185c28545d299ae7fa7618e69d7ec9b432f4d6ee739f2de7a59faab3";
    final Main app;
    final File root;
    final UsbSerialPort serial;
    final UsbDeviceConnection usb;
    UsbInterface iface;
    UsbEndpoint in,out;
    final byte[] pending=new byte[16384];
    int from,to,cen=4,percent=-1;
    String stage="Connecting";
    Extended(Main app,UsbSerialPort serial,UsbDeviceConnection usb){
        this.app=app;this.serial=serial;this.usb=usb;
        root=new File(app.getFilesDir(),"protocols-03");
    }
    static void install(Main app,byte[] pack)throws Exception{
        check(sha(pack).equals(DIGEST),"Protocol pack does not match this build");
        File f=new File(app.getFilesDir(),"protocols-03");
        Files.createDirectories(f.toPath());
        Files.write(new File(f,"Engine.dll").toPath(),pack);
    }
    native int run(String folder,String chip,String action,String path,String tpa,String nativeDir);
    void execute(String chip,String action,File file)throws Exception{
        String base=root.getAbsolutePath()+"/";
        File engine=new File(root,"Engine.dll");
        if(!engine.exists()){
            try(InputStream s=app.getAssets().open("Engine.dmpack")){install(app,load(s,4<<20));}
            catch(FileNotFoundException ex){throw new IOException("Import the matching protocol pack under Files first.");}
        }
        check(sha(Files.readAllBytes(engine.toPath())).equals(DIGEST),"Protocol pack mismatch");
        StringJoiner paths=new StringJoiner(":");
        for(String name:app.getAssets().list("runtime")){
            if(!name.endsWith(".dll"))continue;
            File dll=new File(root,name);
            if(!dll.exists()){
                File tmp=File.createTempFile("runtime",".tmp",root);
                try(InputStream s=app.getAssets().open("runtime/"+name)){
                    Files.copy(s,tmp.toPath(),StandardCopyOption.REPLACE_EXISTING);
                    Files.move(tmp.toPath(),dll.toPath());
                }finally{tmp.delete();}
            }
            paths.add(dll.getAbsolutePath());
        }
        paths.add(engine.getAbsolutePath());
        try{
            System.loadLibrary("System.Security.Cryptography.Native.Android");
            System.loadLibrary("darkman");
            int code=run(base,chip,action+"@"+app.baud,file.getAbsolutePath(),paths.toString(),app.getApplicationInfo().nativeLibraryDir+"/");
            app.event(chip+" · "+action+" · driver result "+code);
            check(code==0,code==6?"Write ended without a confirmed success response. Read back before use.":"Driver stopped ("+code+"). Check boot mode, wiring and input format.");
        }catch(LinkageError err){throw new IOException("Extended runtime needs Android ARM64 and the matching build.");}
    }
    void progress(int cur,int max){
        int next=(int)((long)cur*100/max);
        if(next==percent)return;
        percent=next;String message=stage+" · "+percent+"%";
        app.runOnUiThread(()->{
            app.status.setText(message);app.progress.setIndeterminate(false);app.progress.setProgress(next);
            if(next%5==0)app.event(message);
        });
    }
    void openSpi(UsbDevice device)throws Exception{
        check(device.getVendorId()==0x1a86&&device.getProductId()==0x5512,"CH341A SPI mode required");
        iface=device.getInterface(0);
        for(int i=0;i<iface.getEndpointCount();i++){
            UsbEndpoint ep=iface.getEndpoint(i);
            if(ep.getAddress()==0x82)in=ep;
            if(ep.getAddress()==2)out=ep;
        }
        check(in!=null&&out!=null&&usb.claimInterface(iface,true),"Cannot claim SPI interface");
    }
    void send(byte... b)throws IOException{check(usb.bulkTransfer(out,b,b.length,2000)==b.length,"SPI transfer stopped");}
    void pins(int cs)throws IOException{send((byte)0xab,(byte)(0xb2|cen|cs),(byte)0x7f,(byte)0x20);}
    void closeSpi(){
        if(iface!=null&&out!=null){
            try{send((byte)0xab,(byte)0xb7,(byte)0x40,(byte)0x20);}catch(Exception ignored){}
            usb.releaseInterface(iface);
        }
    }
    static byte reverse(byte v){return (byte)(Integer.reverse(v&255)>>>24);}
    int spiTransfer(byte[] data)throws IOException{
        int opcode=data[0]&255;
        pins(0);
        try{
            for(int i=0;i<data.length;i+=31){
                int n=Math.min(31,data.length-i);
                byte[] tx=new byte[n+1];tx[0]=(byte)0xa8;
                for(int j=0;j<n;j++)tx[j+1]=reverse(data[i+j]);
                send(tx);
                byte[] rx=new byte[32];
                check(usb.bulkTransfer(in,rx,rx.length,2500)==n,"Incomplete SPI reply");
                for(int j=0;j<n;j++)data[i+j]=reverse(rx[j]);
            }
        }finally{pins(1);}
        if(opcode==0x9f&&data.length>=4&&data[1]!=0&&data[1]!=-1)
            check((data[3]&255)>=16&&(data[3]&255)<=24,"Unsupported SPI address width");
        return data.length;
    }
    synchronized int transfer(int op,int a,int b,byte[] data)throws Exception{
        switch(op){
            case 1: serial.setParameters(a,8,1,b);app.event("UART · "+a+" baud");break;
            case 2:
                if(from>=to){from=0;to=serial.read(pending,a<0?30000:Math.max(1,a));}
                int n=Math.min(data.length,to-from);
                if(n>0){System.arraycopy(pending,from,data,0,n);from+=n;}
                return n;
            case 3: serial.write(data,a<=0?15000:a);break;
            case 4:
                if(from>=to){from=0;to=serial.read(pending,2);}
                return to-from;
            case 5:
                from=to=0;
                for(int i=0;i<8&&serial.read(pending,2)>0;i++){}
                break;
            case 6: serial.setDTR(a!=0);break;
            case 7: serial.setRTS(a!=0);break;
            case 8:
                stage=new String[]{"Connecting","Reading","Erasing","Writing","Verifying","Driver warning"}[a];
                percent=-1;app.event(stage);break;
            case 9: if(b>0)progress(a,b);break;
            case 10: pins(1);return 1;
            case 11: send((byte)0xaa,(byte)0x63,(byte)0);break;
            case 12:return spiTransfer(data);
            case 13:cen=a&4;pins(1);break;
            default:return -1;
        }
        return 0;
    }
}
