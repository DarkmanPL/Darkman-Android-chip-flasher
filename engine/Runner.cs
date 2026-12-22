using System;
using System.IO;
using System.Threading;
using System.Drawing;
using BK7231Flasher;

public sealed class Runner:ILogListener {
    bool failed,completed;
    int phase;
    public void addLog(string s,Color c) {
        if(c==Color.Red){Bus.Io(8,5);failed=true;}
        if(c==Color.Green||c==Color.DarkGreen||c==Color.LightGreen)Mark(s);
    }
    void Mark(string s){
        string v=s.ToLowerInvariant();
        if(v.Contains("verified + rebooted")||v.StartsWith("hash matches"))completed=true;
        if((v.Contains("writ")||v.Contains("burn")||v.Contains("flash"))&&
           (v.Contains("done")||v.Contains("success")||v.Contains("verif")||v.Contains("complete")))completed=true;
    }
    public void setState(string s,Color c){
        if(c==Color.Red){failed=true;Bus.Io(8,5);return;}
        string state=s.ToLowerInvariant();
        phase=state.Contains("read")?1:state.Contains("eras")?2:state.Contains("writ")?3:state.Contains("verif")?4:0;
        Bus.Io(8,phase);
        if(c==Color.Green||c==Color.DarkGreen||c==Color.LightGreen)Mark(s);
    }
    public void setProgress(int cur,int max){if(max>0)Bus.Io(9,cur,max);}
    public void onReadResultQIOSaved(byte[] d,string key,string file){}
    public OBKConfig getConfigToWrite()=>null;
    public OBKConfig getConfig()=>null;

    static BaseFlasher Create(BKType t,CancellationToken ct)=>t switch{
        BKType.ALIM3801=>new ALIM3801Flasher(ct),
        BKType.BekenSPI=>new SPIFlasher_Beken(ct),
        BKType.GenericSPI=>new SPIFlasher(ct),
        BKType.BL602 or BKType.BL616 or BKType.BL702=>new BL602Flasher(ct),
        BKType.ECR6600=>new ECR6600Flasher(ct),
        BKType.TR6260=>new TR6260Flasher(ct),
        BKType.GD32VW553=>new GD32VW553Flasher(ct),
        BKType.LN882H or BKType.LN8825=>new LN882HFlasher(ct),
        BKType.RDA5981=>new RDAFlasher(ct),
        BKType.RTL8196C=>new RTL8196CFlasher(ct),
        BKType.RTL8710B or BKType.RTL8720D or BKType.RTL8721DA or BKType.RTL8720E=>new RTLNFlasher(ct),
        BKType.RTL87X0C=>new RTLZ2Flasher(ct),
        BKType.W600=>new W600Flasher(ct),
        BKType.W800=>new W800Flasher(ct),
        BKType.XR806=>new XR806Flasher(ct),
        BKType.XR809=>new XR809Flasher(ct),
        BKType.XR872=>new XR872Flasher(ct),
        >=BKType.BK7231M and <=BKType.BK7258=>new BK7231Flasher.BK7231Flasher(ct),
        _=>throw new NotSupportedException()
    };
    public static unsafe int Run(string chip,string action,string path,IntPtr callback){
        Bus.transfer=(delegate* unmanaged<int,int,int,byte*,int,int>)callback;
        try{
            var t=Enum.Parse<BKType>(chip);
            using var timeout=new CancellationTokenSource(TimeSpan.FromMinutes(45));
            using var f=Create(t,timeout.Token);
            var log=new Runner();
            BK7231Flasher.BK7231Flasher.FLASH_SIZE=0x200000;
            BK7231Flasher.BK7231Flasher.SECTOR_SIZE=4096;
            BK7231Flasher.BK7231Flasher.TOTAL_SECTORS=512;
            var args=action.Split('@');
            action=args[0];
            int rate=args.Length==2?int.Parse(args[1]):115200;
            if(rate is not (115200 or 230400 or 460800 or 921600))return 4;
            f.setBasic(log,"USB",t,t==BKType.ALIM3801?115200:rate);
            f.setReadReplyStyle(5);f.setReadTimeOutMultForLoop(5);f.setBackupName("device");
            if(action=="Probe")return 0;
            try {
                int sectors=t==BKType.ALIM3801?1024:512;
                if(action=="Backup"&&t!=BKType.W600){
                    f.doRead(0,sectors,true);
                    if(log.failed)return 2;
                    var d=f.getReadResult();
                    if(d==null||d.Length<4096)return 2;
                    File.WriteAllBytes(Path.Combine(path,"result.bin"),d);
                    return 0;
                }
                if(action=="Erase"&&t!=BKType.ALIM3801)
                    return f.doErase(0x11000,512-17,true)&&!log.failed?0:3;
                if(action!="Flash")return 4;
                int start=t==BKType.ALIM3801?0x50:t is BKType.BK7231U or BKType.BK7231T or BKType.BK7252?0x11000:0;
                if(f is BK7231Flasher.BK7231Flasher&&Path.GetFileName(path).Contains("_UA_",StringComparison.OrdinalIgnoreCase)){
                    if(t is not (BKType.BK7231M or BKType.BK7231N or BKType.BK7231U or BKType.BK7231T or BKType.BK7238))return 4;
                    if(new FileInfo(path).Length>0x121000)return 4;
                    start=0x11000;
                }
                if(f is ALIM3801Flasher ali)ali.VerifyAfterWrite=true;
                f.doReadAndWrite(start,sectors,path,WriteMode.OnlyWrite);
                if(log.failed)return 5;
                if(f is BK7231Flasher.BK7231Flasher bk)return bk.LastOperationSucceeded?0:5;
                return log.completed?0:6;
            }finally{f.closePort();}
        }catch(TimeoutException){return 7;}catch(IOException){return 8;}catch(Exception){return 9;}
        finally{Bus.transfer=null;}
    }
}
