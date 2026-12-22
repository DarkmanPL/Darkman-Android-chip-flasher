package io.darkman.flash;

import android.app.*;
import android.content.*;
import android.database.Cursor;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.hardware.usb.*;
import android.net.Uri;
import android.os.*;
import android.provider.OpenableColumns;
import android.view.*;
import android.widget.*;
import com.hoho.android.usbserial.driver.*;
import java.util.*;
import java.io.*;
import java.net.*;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.concurrent.*;
import static io.darkman.flash.Firmware.*;

public class Main extends Activity {
    static final int BG=0xff0c1522,CARD=0xff162537,MINT=0xff57e5c4,INK=0xffedf5ff,MUTED=0xffa7bdd2,RED=0xffff9c89;
    final ExecutorService queue=Executors.newSingleThreadExecutor();
    UsbManager usb;
    LinearLayout root,body,tabs;
    TextView status,device,log,fileLabel,pinText;
    ProgressBar progress;
    ScrollView scroll;
    Spinner family;
    String fileName="",pinResult="Open a backup or exported JSON configuration to look for GPIO assignments.";
    Uri input;
    File exporting;
    boolean busy;
    int tab,protocol;
    String action;
    UsbSerialDriver pending;
    final String permission="io.darkman.flash.USB";
    final BroadcastReceiver receiver=new BroadcastReceiver(){
        public void onReceive(Context c,Intent intent){
            if(permission.equals(intent.getAction())&&pending!=null){
                UsbSerialDriver driver=pending;pending=null;
                if(usb.hasPermission(driver.getDevice()))launch(driver,action);
                else state("USB permission denied",false);
            }
        }
    };
    public void onCreate(Bundle b){
        super.onCreate(b);
        usb=getSystemService(UsbManager.class);
        if(Build.VERSION.SDK_INT>=33)registerReceiver(receiver,new IntentFilter(permission),RECEIVER_NOT_EXPORTED);
        else registerReceiver(receiver,new IntentFilter(permission));
        root=column();root.setBackgroundColor(BG);
        root.setOnApplyWindowInsetsListener((v,in)->{
            v.setPadding(dp(18),in.getSystemWindowInsetTop()+dp(12),dp(18),in.getSystemWindowInsetBottom()+dp(6));return in;
        });
        setContentView(root);
        LinearLayout header=row();root.addView(header);
        stretch(header,label("Darkman Flash",25,INK,true));header.addView(label("α  0.1",14,MINT,true));
        status=label("Ready  •  USB OTG",14,MINT,true);root.addView(status);
        progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        progress.setProgressTintList(android.content.res.ColorStateList.valueOf(MINT));
        root.addView(progress,-1,dp(9));
        device=label("No target identified",14,MUTED,false);root.addView(device);
        scroll=new ScrollView(this);body=column();scroll.addView(body);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        log=label("Connect a USB adapter and select the target family.",13,MUTED,false);
        log.setMaxLines(4);log.setTextIsSelectable(true);root.addView(log);
        tabs=row();root.addView(tabs);
        show(0);
    }
    int dp(int d){return Math.round(d*getResources().getDisplayMetrics().density);}
    LinearLayout row(){return new LinearLayout(this);}
    LinearLayout column(){LinearLayout l=row();l.setOrientation(LinearLayout.VERTICAL);return l;}
    void stretch(LinearLayout l,View v){l.addView(v,new LinearLayout.LayoutParams(0,-2,1));}
    GradientDrawable bg(int color){GradientDrawable g=new GradientDrawable();g.setColor(color);g.setCornerRadius(dp(15));return g;}
    TextView label(String t,int size,int color,boolean bold){
        TextView v=new TextView(this);v.setText(t);v.setTextColor(color);v.setTextSize(size);
        v.setPadding(0,dp(4),0,dp(5));v.setLineSpacing(dp(2),1);
        if(bold)v.setTypeface(Typeface.DEFAULT_BOLD);return v;
    }
    LinearLayout card(String title){
        LinearLayout l=column();l.setBackground(bg(CARD));l.setPadding(dp(15),dp(11),dp(15),dp(13));
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(12);body.addView(l,p);
        l.addView(label(title,18,INK,true));return l;
    }
    void note(LinearLayout group,String t){group.addView(label(t,14,MUTED,false));}
    TextView button(String title,int color,Runnable r){
        TextView v=label(title,15,color==MINT?BG:color==RED?RED:INK,true);
        v.setBackground(bg(color==RED?0xff402932:color));v.setGravity(Gravity.CENTER);
        v.setPadding(dp(6),dp(10),dp(6),dp(10));v.setMinHeight(dp(48));v.setFocusable(true);
        v.setOnClickListener(x->{if(!busy)r.run();});return v;
    }
    void add(LinearLayout g,String text,int color,Runnable r){
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(8);g.addView(button(text,color,r),p);
    }
    void show(int page){
        if(tab==0&&family!=null)protocol=family.getSelectedItemPosition();
        tab=page;body.removeAllViews();tabs.removeAllViews();scroll.scrollTo(0,0);
        String[] names={"Flash","Backups","Pins","Guide"};
        for(int i=0;i<4;i++){int j=i;stretch(tabs,button(names[i],i==tab?MINT:BG,()->show(j)));}
        if(page==0){
            LinearLayout a=card("01    Target");
            family=new Spinner(this);
            family.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,new String[]{"Espressif  •  ESP8266 / ESP32","Beken  •  BK7231N / T / BK7238"}));
            family.setSelection(protocol);a.addView(family,-1,dp(52));
            note(a,"UART 115200  ·  3.3 V only  ·  Disconnect mains power. Reset into download mode for each operation.");
            add(a,"Identify chip & memory",0xff284058,()->request("Identify"));
            LinearLayout b=card("02    Firmware");
            note(b,"ESPHome Web 26.9.2  ·  Set up Wi-Fi, discover in Home Assistant and update over the air.");
            add(b,"Install ESPHome starter",MINT,()->confirm("ESPHome"));
            fileLabel=label(fileName.isEmpty()?"No local image selected":fileName,14,MUTED,false);b.addView(fileLabel);
            add(b,"Choose BIN or UF2",0xff284058,()->pick(1));
            add(b,"Flash selected image",0xff284058,()->{if(input==null)pick(1);else confirm("Flash");});
            LinearLayout c=card("03    Maintenance");
            note(c,"BK7231T backups exclude the protected bootloader. ESP erase clears all flash. Beken erase clears only the application.");
            add(c,"Back up flash",0xff284058,()->request("Backup"));
            add(c,"Erase…",RED,()->confirm("Erase"));
        }else if(page==1){
            LinearLayout a=card("Local backups");
            note(a,"Private to this app. Export before uninstalling. A backup may contain Wi-Fi and device credentials. Keep it private.");
            File[] files=getFilesDir().listFiles((dir,name)->name.endsWith(".bin"));
            if(files==null||files.length==0)note(a,"No backups yet. Use Back up flash on the Flash tab.");
            else{
                Arrays.sort(files,(x,y)->Long.compare(y.lastModified(),x.lastModified()));
                for(File f:files){
                    LinearLayout c=card(f.getName());note(c,f.length()/1024+" KiB");
                    add(c,"Export copy",MINT,()->{
                        exporting=f;
                        startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("application/octet-stream").putExtra(Intent.EXTRA_TITLE,f.getName()).addCategory(Intent.CATEGORY_OPENABLE),3);
                    });
                    add(c,"Inspect pins",0xff284058,()->inspect(Uri.fromFile(f)));
                    add(c,"Restore…",0xff284058,()->{exporting=f;protocol=f.getName().startsWith("bk")?1:0;confirm("Restore");});
                }
            }
        }else if(page==2){
            LinearLayout a=card("Pin inspector");
            note(a,"Reads OpenBeken CFG v1–4 and searches for plain-text Tuya pin assignments. Treat results as candidates. Verify the PCB and active levels before driving any output.");
            add(a,"Open backup or JSON",MINT,()->pick(2));
            pinText=label(pinResult,15,INK,false);pinText.setTextIsSelectable(true);a.addView(pinText);
        }else{
            LinearLayout a=card("Connect safely");
            note(a,"Disconnect mains, including neutral. Use a stable isolated 3.3 V supply and 3.3 V UART logic. Connect TX to RX, RX to TX and ground to ground. Use one USB bridge at a time.");
            note(a,"ESP • Hold BOOT during reset and release it. Repeat before every command. Use UART0. C3 and C6 usually use GPIO9 for BOOT.");
            note(a,"Beken • Use UART1. Start an operation, then briefly connect CEN to ground. Use a Tuya bootloader with the standard 0x11000 application layout.");
            LinearLayout b=card("Choose an image");
            note(b,"ESP8266 • UART BIN. ESP32, S2, S3, C3 and C6 • merged factory BIN at 0x0. BK7231N, T and BK7238 • matching Tuya UF2 or OpenBK _UA_ / _QIO_ BIN. QIO bootloader and non-app regions are skipped. Never use an OTA file.");
            note(b,"Use only known, unprotected devices. Confirm the board, flash voltage and image compatibility. Power and wiring must remain stable throughout.");
            LinearLayout cache=card("Prepare offline");
            note(cache,"Cache the starter over Wi-Fi before connecting a time-sensitive bootloader. The app checks each download against the ESPHome manifest.");
            add(cache,"Download all nine starters",0xff284058,()->work("Preparing offline images",()->{
                for(String id:CHIPS)starter(id);
                return "All nine starter files verified and saved.";
            }));
            LinearLayout c=card("Set up ESPHome");
            note(c,"1. Install the starter and reset into normal boot. Use a trusted network during setup.");
            note(c,"2. Join the ESPHome Web access point. Open 192.168.4.1 if needed. Select a 2.4 GHz network.");
            note(c,"3. In Home Assistant open Settings → Devices & services → ESPHome. If discovery fails, add the device by IP. Adopt it in ESPHome Device Builder. Configure GPIOs, API encryption and OTA authentication before regular use.");
            add(c,"Open Wi-Fi settings",MINT,()->startActivity(new Intent(android.provider.Settings.ACTION_WIFI_SETTINGS)));
            LinearLayout d=card("Darkman Flash   /   Alpha");
            note(d,"Author: Darkman\nExperimental. UART hardware validation pending. SRAM is nominal, not free heap. External PSRAM may be unknown. No telemetry. Starter downloads use firmware.esphome.io.");
            add(d,"Open source licences",0xff284058,()->{
                try{dialog("USB serial and ESP RAM loader",new String(stubFile("USB-LICENSE.txt"))+"\n"+new String(stubFile("STUB-LICENSE.txt")));}
                catch(Exception e){log.setText(e.toString());}
            });
        }
    }
    void dialog(String title,String message){new AlertDialog.Builder(this).setTitle(title).setMessage(message).setPositiveButton("OK",null).show();}
    void confirm(String op){
        String detail=op.equals("Erase")?(protocolNow()==0?"All ESP flash contents will be removed.":"Only the Beken application will be removed. Bootloader and settings remain."):
            op.equals("Restore")?"Use only the original device. ESP restores all flash. Beken restores the application only.":
            op.equals("ESPHome")?"Download or reuse the verified ESPHome starter for the detected chip. Standard layouts only.":"Install "+fileName+" on the connected target.";
        new AlertDialog.Builder(this).setTitle(op+" firmware?").setMessage(detail+"\n\nDisconnect mains. A local backup will be made first. Never disconnect USB or power during writing.").setNegativeButton("Cancel",null).setPositiveButton("Continue",(d,i)->request(op)).show();
    }
    int protocolNow(){return tab==0?family.getSelectedItemPosition():protocol;}
    void pick(int id){startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE),id);}
    protected void onActivityResult(int id,int result,Intent intent){
        super.onActivityResult(id,result,intent);
        if(result!=RESULT_OK||intent==null||intent.getData()==null)return;
        Uri uri=intent.getData();
        if(id==1){
            input=uri;fileName="image.bin";
            try(Cursor c=getContentResolver().query(uri,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){
                if(c!=null&&c.moveToFirst()&&!c.isNull(0))fileName=c.getString(0);
            }catch(Exception ignored){}
            fileLabel.setText(fileName);
        }else if(id==2)inspect(uri);
        else if(id==3&&exporting!=null)work("Exporting",()->{
            try(OutputStream out=getContentResolver().openOutputStream(uri,"wt")){Files.copy(exporting.toPath(),out);}
            return "Backup exported";
        });
    }
    void inspect(Uri uri){
        work("Inspecting pins",()->{
            String result=pins(load(getContentResolver().openInputStream(uri),16<<20));
            runOnUiThread(()->{pinResult=result;show(2);});return "Pin inspection complete";
        });
    }
    void state(String msg,boolean active){
        busy=active;if(family!=null)family.setEnabled(!active);status.setText(msg);progress.setIndeterminate(active);
        if(!active){progress.setProgress(0);getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);}
        else getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }
    interface Job{String run()throws Exception;}
    void work(String title,Job job){
        state(title,true);log.setText(title);
        queue.execute(()->{
            try{String result=job.run();runOnUiThread(()->{state("Ready",false);log.setText(result);if(tab==1)show(1);});}
            catch(Exception e){runOnUiThread(()->{state("Operation stopped",false);log.setText(e.getMessage()==null?e.toString():e.getMessage());});}
        });
    }
    void request(String op){
        protocol=protocolNow();
        List<UsbSerialDriver> list=UsbSerialProber.getDefaultProber().findAllDrivers(usb);
        if(list.size()!=1){dialog("USB adapter",list.isEmpty()?"No supported USB adapter found. Check OTG and the data cable.":"Connect just one USB adapter.");return;}
        UsbSerialDriver driver=list.get(0);
        if(usb.hasPermission(driver.getDevice()))launch(driver,op);
        else{
            pending=driver;action=op;state("Allow USB access",true);
            usb.requestPermission(driver.getDevice(),PendingIntent.getBroadcast(this,0,new Intent(permission).setPackage(getPackageName()),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT));
        }
    }
    byte[] stubFile(String name)throws IOException{return load(getAssets().open(name),1<<20);}
    byte[] starter(String chip)throws Exception{
        Properties p=new Properties();
        try(InputStream f=getAssets().open("starters.properties")){p.load(f);}
        String[] spec=p.getProperty(chip).split(" ");
        File cache=new File(getFilesDir(),spec[1]+".starter");
        if(cache.exists()){
            byte[] d=Files.readAllBytes(cache.toPath());if(sha(d).equals(spec[1]))return d;
        }
        runOnUiThread(()->status.setText("Downloading ESPHome"));
        URLConnection url=new URL("https://firmware.esphome.io/esphome-web/"+spec[0]).openConnection();
        url.setConnectTimeout(15000);url.setReadTimeout(30000);
        byte[] d=load(url.getInputStream(),4<<20);
        check(sha(d).equals(spec[1]),"Starter SHA-256 mismatch");
        Files.write(cache.toPath(),d);return d;
    }
    class Wire implements Target.Link{
        final UsbSerialPort port;
        final byte[] buf=new byte[8192];
        int pos,end;long last;
        Wire(UsbSerialPort p){port=p;}
        public void send(byte[] b)throws Exception{port.write(b,5000);}
        public int next(long deadline)throws Exception{
            while(pos>=end){
                int remaining=(int)(deadline-Target.until(0));
                if(remaining<=0)throw new InterruptedIOException("UART timeout. Reset and reconnect.");
                pos=0;end=port.read(buf,Math.min(remaining,500));
            }
            return buf[pos++]&255;
        }
        public void report(String stage,int done,int total){
            long now=SystemClock.elapsedRealtime();if(done>0&&done<total&&now-last<150)return;last=now;
            runOnUiThread(()->{
                int percent=total==0?0:(int)(100L*done/total);
                status.setText(stage+(total==0?"":"  ·  "+percent+"%"));
                progress.setIndeterminate(total==0);progress.setProgress(percent);
            });
        }
        public byte[] stub(String chip)throws Exception{return stubFile(chip+".json");}
    }
    void launch(UsbSerialDriver driver,String op){
        device.setText(driver.getClass().getSimpleName()+"  ·  115200 baud");
        work(protocol==0?"Waiting for ESP download mode":"Pulse CEN to ground now",()->{
            UsbDeviceConnection conn=usb.openDevice(driver.getDevice());check(conn!=null,"USB access failed");
            try(UsbSerialPort port=driver.getPorts().get(0)){
                port.open(conn);port.setParameters(115200,8,1,0);
                Wire wire=new Wire(port);
                Target t=protocol==0?new Esp(wire):new Beken(wire);
                t.connect();
                runOnUiThread(()->device.setText(t.description()));
                if(op.equals("Identify"))return "Identified. Reset into download mode before the next operation.";
                Firmware fw=null;
                if(op.equals("ESPHome")||op.equals("Flash")){
                    boolean web=op.equals("ESPHome");
                    if(web&&protocol==1)check(t.size==0x200000,"Requires a 2 MiB Tuya layout");
                    if(web&&t.chip.equals("esp8266"))check(t.size>=0x100000,"Requires 1 MiB or more");
                    byte[] data=web?starter(t.chip):load(getContentResolver().openInputStream(input),16<<20);
                    fw=parse(t.chip,t.size,web?"starter":fileName,data);
                }
                if(op.equals("Restore")){
                    byte[] data=Files.readAllBytes(exporting.toPath());
                    int start=t.chip.equals("bk7231t")?APP:0;
                    check(exporting.getName().equals(backupName(t,start,sha(data)))&&data.length==t.size-start,"Backup chip, size or digest mismatch");
                    fw=protocol==0?new Firmware(0,data):new Firmware(APP,Arrays.copyOfRange(data,APP-start,END-start));
                }
                save(t);
                if(op.equals("Backup"))return "Saved privately. Open Backups to export.";
                if(op.equals("Erase"))t.erase();else t.write(fw);
                if(op.equals("ESPHome"))runOnUiThread(()->show(3));
                return op+" verified. Reset into normal boot mode.";
            }finally{conn.close();}
        });
    }
    String backupName(Target t,int start,String hash){
        return t.chip+(start==0?"-full-":"-from-11000-")+hash+".bin";
    }
    void save(Target t)throws Exception{
        runOnUiThread(()->log.setText("Saving a backup before any changes. Keep USB connected."));
        int start=t.chip.equals("bk7231t")?APP:0;
        byte[] data=t.read(start,t.size-start);
        String hash=sha(data);
        File tmp=File.createTempFile("read-",".part",getFilesDir());
        try{
            try(FileOutputStream out=new FileOutputStream(tmp)){out.write(data);out.getFD().sync();}
            check(sha(Files.readAllBytes(tmp.toPath())).equals(hash),"Backup storage verification failed");
            Files.move(tmp.toPath(),new File(getFilesDir(),backupName(t,start,hash)).toPath(),StandardCopyOption.REPLACE_EXISTING);
        }finally{tmp.delete();}
        runOnUiThread(()->log.setText("Backup saved. Keep power and USB connected."));
    }
    public void onBackPressed(){if(!busy){if(tab!=0)show(0);else super.onBackPressed();}}
    protected void onDestroy(){unregisterReceiver(receiver);queue.shutdown();super.onDestroy();}
}
