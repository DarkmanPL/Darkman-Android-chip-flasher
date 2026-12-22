using System;
using System.IO;
using System.Linq;
using System.Text.RegularExpressions;
using System.Runtime.InteropServices;
static unsafe class ProtocolTests{
    static byte[] flash=new byte[1<<19];
    static byte status;
    [UnmanagedCallersOnly]
    static int Io(int op,int a,int b,byte* ptr,int count){
        if(op!=12)return 0;
        var data=new Span<byte>(ptr,count);
        int start=count>=4?(data[1]<<16)|(data[2]<<8)|data[3]:0;
        switch(data[0]){
            case 0x9f:data[1]=0xef;data[2]=0x40;data[3]=19;break;
            case 0x06:status=2;break;
            case 0x15:case 0x35:data[1]=0;break;
            case 0x05:data[1]=status;break;
            case 0x01:status=0;break;
            case 0x03:flash.AsSpan(start,count-4).CopyTo(data[4..]);break;
            case 0x20:flash.AsSpan(start,4096).Fill(255);status=0;break;
            case 0xc7:Array.Fill(flash,(byte)255);status=0;break;
            case 0x02:data[4..].CopyTo(flash.AsSpan(start));status=0;break;
            default:return -1;
        }
        return count;
    }
    static void Check(bool condition,string label){if(!condition)throw new Exception(label);}
    static void Main(){
        var text=File.ReadAllText("app/src/main/java/io/darkman/flash/Extended.java").Split("CHOICES={")[1].Split("};")[0];
        var names=Regex.Matches(text,"\"([A-Za-z0-9]+)[^\"]*\"").Select(m=>m.Groups[1].Value).Skip(2).ToArray();
        Check(names.Length==33,"Target count");
        foreach(string chip in names)Check(Runner.Run(chip,"Probe","",IntPtr.Zero)==0,chip);
        Console.WriteLine("All 33 profile constructors passed");
        IntPtr bus=(IntPtr)(delegate* unmanaged<int,int,int,byte*,int,int>)&Io;
        var dir=Directory.CreateTempSubdirectory("darkman");
        var path=Path.Combine(dir.FullName,"result.bin");
        try{
            new Random(87).NextBytes(flash);
            Check(Runner.Run("GenericSPI","Backup",dir.FullName,bus)==0,"read");
            Check(File.ReadAllBytes(path).SequenceEqual(flash),"backup data");
            Check(Runner.Run("GenericSPI","Erase","",bus)==0&&flash.All(v=>v==255),"erase");
            byte[] image=File.ReadAllBytes(path)[..4096]; File.WriteAllBytes(path,image);
            Check(Runner.Run("GenericSPI","Flash",path,bus)==0&&flash.Take(image.Length).SequenceEqual(image),"write");
            Check(Runner.Run("ALIM3801","Erase","",bus)==4,"unsupported erase");
            Check(Runner.Run("W600","Backup","",bus)==4,"unsupported backup");
            Console.WriteLine("Simulated SPI read, erase, write and unsupported operations passed");
        }finally{File.Delete(path);dir.Delete();}
    }
}
