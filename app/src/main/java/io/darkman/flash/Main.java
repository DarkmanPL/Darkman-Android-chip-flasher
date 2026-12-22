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
    Spinner family,offline;
    List<Catalog> catalog=Collections.emptyList();
    Catalog selected;
    final ArrayDeque<String> history=new ArrayDeque<>();
    TextView logView;
    boolean autoBoot=true;
    int previousPercent=-1;
    String lastStage="";
    void event(String msg){
        String time=java.time.LocalTime.now().format(java.time.format.DateTimeFormatter.ofPattern("HH:mm:ss",Locale.ROOT));
        runOnUiThread(()->{
            history.addFirst(time+"  "+msg);
            if(history.size()>300)history.removeLast();
            if(tab==4&&logView!=null)logView.setText(String.join("\n",history));
        });
    }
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
                else {state("USB permission denied",false);event("USB permission denied");}
            }
        }
    };
    public void onCreate(Bundle b){
        super.onCreate(b);
        try{catalog=Catalog.read(getFilesDir(),getAssets().open("starters.properties"),getAssets().open("releases.txt"));}
        catch(IOException e){event("Firmware catalogue unavailable");}
        usb=getSystemService(UsbManager.class);
        if(Build.VERSION.SDK_INT>=33)registerReceiver(receiver,new IntentFilter(permission),RECEIVER_NOT_EXPORTED);
        else registerReceiver(receiver,new IntentFilter(permission));
        root=column();root.setBackgroundColor(BG);
        root.setOnApplyWindowInsetsListener((v,in)->{
            v.setPadding(dp(18),in.getSystemWindowInsetTop()+dp(12),dp(18),in.getSystemWindowInsetBottom()+dp(6));return in;
        });
        setContentView(root);
        LinearLayout header=row();root.addView(header);
        stretch(header,label("Darkman Flash",25,INK,true));header.addView(label("α  0.2",14,MINT,true));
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
        String[] names={"Flash","Files","Pins","Guide","Logs"};
        for(int i=0;i<names.length;i++){
            int j=i;TextView v=button(names[i],i==tab?MINT:BG,()->show(j));
            v.setTextSize(13);v.setPadding(0,0,0,0);
            v.setOnClickListener(x->{if(!busy||j==4)show(j);});stretch(tabs,v);
        }
        if(page==0){
            LinearLayout a=card("01    Target");
            family=new Spinner(this);
            family.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,new String[]{"Espressif  •  ESP8266 / ESP32","Beken  •  BK7231N / T / BK7238"}));
            family.setSelection(protocol);a.addView(family,-1,dp(52));
            CheckBox reset=new CheckBox(this);reset.setText("Automatic ESP download mode");reset.setChecked(autoBoot);
            reset.setOnCheckedChangeListener((v,on)->autoBoot=on);a.addView(reset);
            note(a,"UART 115200  ·  3.3 V only  ·  Disconnect mains power. Use manual BOOT if reset lines are missing.");
            add(a,"Identify chip & memory",0xff284058,()->request("Identify"));
            LinearLayout b=card("02    Firmware");
            ArrayList<Object> choices=new ArrayList<>();
            for(Catalog item:catalog)if(item.file.isFile())choices.add(item);
            choices.add("Local BIN or UF2");
            offline=new Spinner(this);
            offline.setAdapter(new ArrayAdapter<Object>(this,android.R.layout.simple_spinner_dropdown_item,choices));
            if(selected!=null&&choices.contains(selected))offline.setSelection(choices.indexOf(selected));
            else if(input!=null)offline.setSelection(choices.size()-1);
            b.addView(offline,-1,dp(58));
            fileLabel=label(fileName,14,MUTED,false);b.addView(fileLabel);
            add(b,"Install selected firmware",MINT,()->{
                Object o=offline.getSelectedItem();
                selected=o instanceof Catalog?(Catalog)o:null;
                if(selected==null&&input==null){pick(1);return;}
                if(selected!=null&&selected.chip.startsWith("bk")!=(protocolNow()==1)){
                    dialog("Different family","Change the target family to match your selection.");return;
                }
                confirm("Flash");
            });
            add(b,"Manage offline firmware",0xff284058,()->show(5));
            add(b,"Choose local BIN or UF2",0xff284058,()->pick(1));
            LinearLayout c=card("03    Maintenance");
            note(c,"BK7231T backups exclude the protected bootloader. ESP erase clears all flash. Beken erase clears only the application.");
            add(c,"Back up flash",0xff284058,()->request("Backup"));
            add(c,"Erase…",RED,()->confirm("Erase"));
        }else if(page==1){
            LinearLayout a=card("Local backups");
            add(a,"Offline firmware library",0xff284058,()->show(5));
            note(a,"Private to this app. Filenames include the target MAC. Export before uninstalling. A backup may contain Wi-Fi and device credentials. Keep it private.");
            File[] files=getFilesDir().listFiles((dir,name)->name.endsWith(".bin"));
            if(files==null||files.length==0)note(a,"No backups yet. Use Back up flash on the Flash tab.");
            else{
                Arrays.sort(files,(x,y)->Long.compare(y.lastModified(),x.lastModified()));
                for(File f:files){
                    String nice=f.getName().replaceFirst("(\\d{2})-(\\d{2})(-\\d+)?\\.bin$","$1:$2$3");
                    LinearLayout c=card(nice);note(c,Target.capacityText((int)f.length()));
                    add(c,"Export copy",MINT,()->{
                        exporting=f;
                        startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("application/octet-stream").putExtra(Intent.EXTRA_TITLE,f.getName()).addCategory(Intent.CATEGORY_OPENABLE),3);
                    });
                    add(c,"Inspect pins",0xff284058,()->inspect(Uri.fromFile(f)));
                    add(c,"Restore…",0xff284058,()->{exporting=f;protocol=f.getName().toLowerCase(Locale.ROOT).startsWith("bk")?1:0;confirm("Restore");});
                }
            }
        }else if(page==2){
            LinearLayout a=card("Pin inspector");
            note(a,"Reads OpenBeken CFG v1–4 and searches for plain-text Tuya pin assignments. Treat results as candidates. Verify the PCB and active levels before driving any output.");
            add(a,"Open backup or JSON",MINT,()->pick(2));
            pinText=label(pinResult,15,INK,false);pinText.setTextIsSelectable(true);a.addView(pinText);
        }else{
            if(page==4){
                LinearLayout logs=card("Session log");
                note(logs,"Newest first · 300 events · Public firmware names only. Raw device data and MAC addresses are omitted.");
                add(logs,"Clear log",0xff284058,()->{history.clear();logView.setText("");});
                logView=label(String.join("\n",history),13,INK,false);logView.setTextIsSelectable(true);logs.addView(logView);return;
            }
            if(page==5){downloads();return;}
            LinearLayout a=card("Connect safely");
            note(a,"Disconnect mains, including neutral. Use a stable isolated 3.3 V supply and 3.3 V UART logic. Connect TX to RX, RX to TX and ground to ground. Use one USB bridge at a time.");
            note(a,"ESP • Auto mode uses DTR/RTS or native USB Serial/JTAG. For manual mode, hold BOOT during reset and release it. Use UART0. C3 and C6 usually use GPIO9 for BOOT.");
            note(a,"Beken • Use UART1. Start an operation, then briefly connect CEN to ground. Use a Tuya bootloader with the standard 0x11000 application layout.");
            LinearLayout b=card("Choose an image");
            note(b,"ESP8266 • UART BIN. ESP32, S2, S3, C3 and C6 • merged factory BIN at 0x0. BK7231N, T and BK7238 • matching Tuya UF2 or OpenBK _UA_ / _QIO_ BIN. QIO bootloader and non-app regions are skipped. Never use an OTA file.");
            note(b,"Use only known, unprotected devices. Confirm the board, flash voltage and image compatibility. Power and wiring must remain stable throughout.");
            LinearLayout cache=card("Offline library");
            note(cache,"Choose ESPHome, Tasmota or OpenBeken. Downloads stay in private storage and can also be saved to a folder.");
            add(cache,"Manage offline firmware",0xff284058,()->show(5));
            LinearLayout c=card("Set up ESPHome");
            note(c,"1. Install the starter and reset into normal boot. Use a trusted network during setup.");
            note(c,"2. Join the ESPHome Web access point. Open 192.168.4.1 if needed. Select a 2.4 GHz network.");
            note(c,"3. In Home Assistant open Settings → Devices & services → ESPHome. If discovery fails, add the device by IP. Adopt it in ESPHome Device Builder. Configure GPIOs, API encryption and OTA authentication before regular use.");
            add(c,"Open Wi-Fi settings",MINT,()->startActivity(new Intent(android.provider.Settings.ACTION_WIFI_SETTINGS)));
            LinearLayout d=card("Darkman Flash   /   Alpha");
            note(d,"Author: Darkman\nExperimental. UART hardware validation pending. SRAM is nominal, not free heap. External PSRAM may be unknown. No telemetry. Downloads use firmware.esphome.io and GitHub Releases.");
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
            "Install "+(selected==null?fileName:selected.toString())+" on the connected target.";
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
            selected=null;offline.setSelection(offline.getCount()-1);fileLabel.setText(fileName);
        }else if(id==6)downloadBatch(uri);
        else if(id==2)inspect(uri);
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
        state(title,true);log.setText(title);event(title);previousPercent=-1;lastStage="";
        queue.execute(()->{
            try{String result=job.run();runOnUiThread(()->{state("Ready",false);log.setText(result);event(result);if(tab==1||tab==5)show(tab);});}
            catch(Exception e){runOnUiThread(()->{state("Operation stopped",false);event("Stopped · "+e.getClass().getSimpleName());log.setText(e.getMessage()==null?e.toString():e.getMessage());});}
        });
    }
    void request(String op){
        protocol=protocolNow();event("Requested · "+op);
        List<UsbSerialDriver> list=UsbSerialProber.getDefaultProber().findAllDrivers(usb);
        if(list.size()!=1){event("USB adapters found: "+list.size());dialog("USB adapter",list.isEmpty()?"No supported USB adapter found. Check OTG and the data cable.":"Connect just one USB adapter.");return;}
        UsbSerialDriver driver=list.get(0);
        if(usb.hasPermission(driver.getDevice()))launch(driver,op);
        else{
            pending=driver;action=op;state("Allow USB access",true);
            usb.requestPermission(driver.getDevice(),PendingIntent.getBroadcast(this,0,new Intent(permission).setPackage(getPackageName()),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT));
        }
    }
    byte[] stubFile(String name)throws IOException{return load(getAssets().open(name),1<<20);}
    final List<Catalog> batch=new ArrayList<>();
    void downloads(){
        LinearLayout c=card("Offline firmware");
        note(c,"Select images below. The private library is available on Flash. Choose a folder to save visible copies as well.");
        List<CheckBox> boxes=new ArrayList<>();
        Runnable collect=()->{
            batch.clear();
            for(int i=0;i<boxes.size();i++)if(boxes.get(i).isChecked())batch.add(catalog.get(i));
        };
        add(c,"Download to app",MINT,()->{collect.run();downloadBatch(null);});
        add(c,"Save to app + choose folder",0xff284058,()->{
            collect.run();if(batch.isEmpty()){dialog("Select firmware","Tick at least one image.");return;}
            startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE),6);
        });
        CheckBox all=new CheckBox(this);all.setText("Select all");c.addView(all);
        all.setOnCheckedChangeListener((v,on)->{for(CheckBox b:boxes)b.setChecked(on);});
        String title="";
        for(Catalog image:catalog){
            if(!title.equals(image.title)){
                title=image.title;c=card(title+"  "+image.version);
            }
            CheckBox b=new CheckBox(this);boxes.add(b);
            b.setText(Target.model(image.chip)+(image.file.exists()?"  ·  Saved":""));
            b.setTextColor(image.file.exists()?MINT:INK);c.addView(b);
        }
    }
    void downloadBatch(Uri tree){
        if(batch.isEmpty()){dialog("Select firmware","Tick at least one image.");return;}
        work("Checking downloads",()->{
            int ok=0;
            for(Catalog image:batch){
                try{
                    event((image.file.exists()?"Checking ":"Downloading ")+image);
                    runOnUiThread(()->status.setText(image.toString()));
                    byte[] data=image.download();event("SHA-256 verified · "+image);
                    if(tree!=null){
                        Uri dir=android.provider.DocumentsContract.buildDocumentUriUsingTree(tree,android.provider.DocumentsContract.getTreeDocumentId(tree));
                        Uri dest=android.provider.DocumentsContract.createDocument(getContentResolver(),dir,"application/octet-stream",image.exportName());
                        check(dest!=null,"Cannot create file");
                        try(OutputStream out=getContentResolver().openOutputStream(dest)){out.write(data);}
                        event("Folder copy saved · "+image);
                    }
                    ok++;
                }catch(Exception e){event("Failed · "+image+" · "+e.getClass().getSimpleName());}
            }
            return ok+" of "+batch.size()+" completed. See Logs for details.";
        });
    }
    class Wire implements Target.Link{
        final UsbSerialPort port;
        final byte[] buf=new byte[8192];
        int pos,end;long last;
        Wire(UsbSerialPort p){port=p;}
        public void event(String msg){Main.this.event(msg);}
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
                if(!lastStage.equals(stage)||percent/5!=previousPercent/5){
                    event(stage+(total==0?"":" · "+percent+"%"));previousPercent=percent;lastStage=stage;
                }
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
                UsbDevice usbDevice=driver.getDevice();
                boolean nativeUsb=usbDevice.getVendorId()==0x303a&&usbDevice.getProductId()==0x1001;
                event(driver.getClass().getSimpleName()+" · 115200 baud");
                if(protocol==0&&autoBoot){
                    event(nativeUsb?"Automatic boot · ESP USB Serial/JTAG":"Automatic boot · DTR/RTS");
                    try{
                        Boot.enter(new Boot.Lines(){
                            public void dtr(boolean on)throws IOException{port.setDTR(on);}
                            public void rts(boolean on)throws IOException{port.setRTS(on);}
                            public void waitMs(int ms)throws InterruptedException{Thread.sleep(ms);}
                        },nativeUsb);
                    }catch(UnsupportedOperationException|IOException e){
                        event("Control lines unavailable · use manual BOOT");
                        runOnUiThread(()->status.setText("Hold BOOT and pulse RESET now"));
                    }
                }
                Wire wire=new Wire(port);
                Target t=protocol==0?new Esp(wire):new Beken(wire);
                t.connect();
                event("Detected "+Target.model(t.chip)+" · "+Target.capacityText(t.size));
                runOnUiThread(()->device.setText(t.description()));
                if(op.equals("Identify"))return "Identified. Select an operation.";
                Firmware fw=null;
                if(op.equals("Flash")){
                    if(selected!=null){
                        check(selected.chip.equals(t.chip),"Firmware target does not match detected chip");
                        if(protocol==1)check(t.size==0x200000,"Requires a 2 MiB Tuya layout");
                        if(t.chip.equals("esp8266"))check(t.size>=0x100000,"Requires 1 MiB or more");
                        event("Validating "+selected);
                        fw=parse(t.chip,t.size,selected.name,selected.verified());
                    }else fw=parse(t.chip,t.size,fileName,load(getContentResolver().openInputStream(input),16<<20));
                }
                if(op.equals("Restore")){
                    byte[] data=Files.readAllBytes(exporting.toPath());
                    int start=t.chip.equals("bk7231t")?APP:0;
                    String name=exporting.getName(),hash=sha(data);
                    String legacy=t.chip+(start==0?"-full-":"-from-11000-")+hash+".bin";
                    boolean matches=name.equals(legacy)||getSharedPreferences("backups",0).getString(name,"").equals(t.chip+" "+start+" "+hash);
                    check(matches&&data.length==t.size-start,"Backup chip, size or digest mismatch");
                    if(!name.equals(legacy)&&protocol==0&&!name.contains("MAC-unavailable"))
                        check(name.contains("_"+t.mac+"_"),"Backup belongs to a different device");
                    fw=protocol==0?new Firmware(0,data):new Firmware(APP,Arrays.copyOfRange(data,APP-start,END-start));
                }
                save(t);
                if(op.equals("Backup"))return "Saved privately. Open Files to export.";
                if(op.equals("Erase"))t.erase();else t.write(fw);
                if(op.equals("Flash")&&selected!=null&&selected.title.equals("ESPHome"))runOnUiThread(()->{if(tab!=4)show(3);});
                return op+" verified. Reset into normal boot mode.";
            }finally{conn.close();}
        });
    }
    void save(Target t)throws Exception{
        runOnUiThread(()->log.setText("Saving a backup before any changes. Keep USB connected."));
        int start=t.chip.equals("bk7231t")?APP:0;
        event("Reading backup · "+(start==0?"full":"from 0x11000"));
        byte[] data=t.read(start,t.size-start);
        if(t instanceof Beken)((Beken)t).readMac(data,start);
        String base=Target.backupBase(t.chip,start,t.mac,java.time.LocalDateTime.now());
        File dst=new File(getFilesDir(),base+".bin");
        for(int i=2;dst.exists();i++)dst=new File(getFilesDir(),base+"-"+i+".bin");
        String hash=sha(data);
        File tmp=File.createTempFile("read-",".part",getFilesDir());
        try{
            try(FileOutputStream out=new FileOutputStream(tmp)){out.write(data);out.getFD().sync();}
            check(sha(Files.readAllBytes(tmp.toPath())).equals(hash),"Backup storage verification failed");
            check(getSharedPreferences("backups",0).edit().putString(dst.getName(),t.chip+" "+start+" "+hash).commit(),"Could not save backup metadata");
            Files.move(tmp.toPath(),dst.toPath());
            event("Backup saved · SHA-256 verified");
        }finally{tmp.delete();}
        runOnUiThread(()->log.setText("Backup saved. Keep power and USB connected."));
    }
    public void onBackPressed(){if(!busy){if(tab!=0)show(0);else super.onBackPressed();}}
    protected void onDestroy(){unregisterReceiver(receiver);queue.shutdown();super.onDestroy();}
}
