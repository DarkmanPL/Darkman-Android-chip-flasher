using System;
using System.IO;
using System.Text;
using System.Threading;
using System.Threading.Tasks;

namespace BK7231Flasher {
 internal static class Utils {
    public static unsafe byte[] ToBytes<T>(T value) where T:unmanaged {
        return new ReadOnlySpan<byte>(&value,sizeof(T)).ToArray();
    }
    public static T FromBytes<T>(byte[] bytes) where T:unmanaged =>
        System.Runtime.InteropServices.MemoryMarshal.Read<T>(bytes);
 }
 public class OBKConfig {
    public string longDeviceName,shortDeviceName,webappRoot;
    public byte[] efdata;
    public void saveConfig(BKType t)=>throw new NotSupportedException();
    public byte[] getData()=>throw new NotSupportedException();
    public static bool isValid(byte[] b,int i)=>false;
  public byte[] raw=>throw new NotSupportedException(); }
}
public static unsafe class Bus {
    public static delegate* unmanaged<int,int,int,byte*,int,int> transfer;
    public static int Io(int op,int a=0,int b=0,byte[] buf=null,int offset=0,int count=0){
        if(transfer==null)throw new IOException("USB not open");
        if(buf!=null&&(offset<0||count<0||offset>buf.Length-count))throw new ArgumentException();
        fixed(byte* ptr=buf){
            int result=transfer(op,a,b,ptr+offset,count);
            if(result<0)throw new IOException("USB transaction failed");
            return result;
        }
    }
}
public class CH341DEV {
    public static string GetDllDiagnostics()=>"Android USB host";
    public int usb_id;
    public CH341DEV(int index=0){}
    public int Ch341Open()=>Bus.Io(10);
    public int Ch341SetI2CSpeed(int n)=>Bus.Io(11,n);
    public string getLastError()=>"CH341 SPI failure";
    public void Ch341Close(){}
    public byte[] Ch341SPI4Stream(byte[] input){
        var response=(byte[])input.Clone();
        Bus.Io(12,0,0,response,0,response.Length);
        return response;
    }
}
public static class CH341 {
    public static bool CH341SetOutput(int index,int enable,int dir,int data)=>Bus.Io(13,data)>=0;
}
namespace System.IO.Ports {
 public enum Handshake {None}
 public enum Parity {None,Odd,Even}
 public enum StopBits {None,One,Two}
 public enum SerialError {RXOver,Overrun,RXParity,Frame,TXFull}
 public class SerialErrorReceivedEventArgs:EventArgs{public SerialError EventType;}
 public delegate void SerialDataReceivedEventHandler(object sender,SerialDataReceivedEventArgs e);
 public class SerialDataReceivedEventArgs:EventArgs{}
 public class SerialPort:IDisposable {
    public Handshake Handshake{get;set;}
    int baud; Parity parity;
    public int BaudRate {get=>baud;set{baud=value;if(IsOpen)Configure();}}
    public Parity Parity {get=>parity;set{parity=value;if(IsOpen)Configure();}}
    public bool IsOpen{get;private set;}
    public Encoding Encoding{get;set;}=Encoding.ASCII;
    public int ReadTimeout{get;set;}=-1;
    public int WriteTimeout{get;set;}=-1;
    public int ReadBufferSize{get;set;}=16384;
    public int WriteBufferSize{get;set;}=16384;
    public bool DtrEnable{set=>Bus.Io(6,value?1:0);}
    public bool RtsEnable{set=>Bus.Io(7,value?1:0);}
    public int BytesToRead=>Bus.Io(4);
    public int BytesToWrite=>0;
    public Stream BaseStream=>Stream.Null;
    public event EventHandler<SerialErrorReceivedEventArgs> ErrorReceived;
    SerialDataReceivedEventHandler receiver;
    int watching;
    public event SerialDataReceivedEventHandler DataReceived {
        add{receiver+=value;StartWatcher();}
        remove{receiver-=value;}
    }
    void StartWatcher(){
        if(Interlocked.Exchange(ref watching,1)!=0)return;
        Task.Run(()=>{
            try{
                while(IsOpen&&receiver!=null){
                    if(BytesToRead>0)receiver?.Invoke(this,new SerialDataReceivedEventArgs());
                    else Thread.Sleep(2);
                }
            }catch(IOException){Close();}
            finally{Interlocked.Exchange(ref watching,0);}
        });
    }
    public SerialPort(string name,int baud,Parity parity=Parity.None,int bits=8,StopBits stop=StopBits.One){
        this.baud=baud;this.parity=parity;
        if(bits!=8||stop!=StopBits.One)throw new NotSupportedException();
    }
    void Configure()=>Bus.Io(1,baud,(int)parity);
    public void Open(){Configure();IsOpen=true;}
    public void Close(){IsOpen=false;}
    public void Dispose()=>Close();
    public void DiscardInBuffer()=>Bus.Io(5);
    public void DiscardOutBuffer(){}
    public int Read(byte[] data,int pos,int count){
        if(!IsOpen)throw new IOException();
        int n=Bus.Io(2,ReadTimeout,0,data,pos,count);
        if(n==0&&count!=0)throw new TimeoutException();
        return n;
    }
    public int ReadByte(){byte[] b=new byte[1];Read(b,0,1);return b[0];}
    public void Write(byte[] data,int pos,int count){
        if(!IsOpen)throw new IOException();
        Bus.Io(3,WriteTimeout,0,data,pos,count);
    }
    public void Write(string s){var b=Encoding.GetBytes(s);Write(b,0,b.Length);}
    public void WriteLine(string s)=>Write(s+"\n");
    public string ReadLine(){
        var s=new StringBuilder();int ch;
        while((ch=ReadByte())!=10){if(s.Length>65536)throw new IOException();s.Append((char)ch);}
        return s.ToString();
    }
    public string ReadExisting(){
        var b=new byte[BytesToRead];return b.Length==0?"":Encoding.GetString(b,0,Read(b,0,b.Length));
    }
 }
}
