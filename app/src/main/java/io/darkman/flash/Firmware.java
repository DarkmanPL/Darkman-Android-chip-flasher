package io.darkman.flash;

import java.io.*;
import java.util.*;
import java.util.regex.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

final class Firmware {
    static final int APP=0x11000, END=0x132000;
    static final String[] CHIPS={"esp8266","esp32","esp32s2","esp32s3","esp32c3","esp32c6","bk7231n","bk7231t","bk7238"};
    static final int[] IDS={-1,0,2,9,5,13};
    static final int[] SRAM={160,520,320,512,400,512,256,256,0};
    static int idx(String chip){return Arrays.asList(CHIPS).indexOf(chip);}
    static void check(boolean ok,String msg) throws IOException {if(!ok) throw new IOException(msg);}
    static int le(byte[] d,int i){return (d[i]&255)|((d[i+1]&255)<<8)|((d[i+2]&255)<<16)|(d[i+3]<<24);}
    static String sha(byte[] d)throws Exception{
        StringBuilder s=new StringBuilder();
        for(byte b:MessageDigest.getInstance("SHA-256").digest(d))s.append(String.format(Locale.ROOT,"%02x",b));
        return s.toString();
    }
    static byte[] load(InputStream stream,int max)throws IOException{
        try(InputStream in=stream; ByteArrayOutputStream out=new ByteArrayOutputStream()){
            check(in!=null,"Cannot open file");
            byte[] buf=new byte[16384];int n;
            while((n=in.read(buf))!=-1){check(out.size()+n<=max,"File exceeds size limit");out.write(buf,0,n);}
            return out.toByteArray();
        }
    }
    final int offset;
    final byte[] data;
    Firmware(int start,byte[] bytes){offset=start;data=bytes;}
    static Firmware parse(String chip,int capacity,String filename,byte[] d)throws IOException{
        check(d.length>=4096 && idx(chip)>=0,"Missing or incomplete image");
        String name=filename.toLowerCase(Locale.ROOT);
        check(!name.contains(".ota.")&&!name.contains("_ug_")&&!name.endsWith(".rbl"),"Choose a UART image, not OTA");
        if(chip.startsWith("bk")){
            check(capacity>=END,"Unsupported Beken layout");
            if(le(d,0)==0x0a324655)return new Firmware(APP,uf2(chip,d));
            check(name.endsWith(".bin")&&name.contains(chip)&&(name.contains("_ua_")||name.contains("_qio_")),
                  "Choose a matching OpenBK…_UA_ or _QIO_ BIN, or a LibreTiny Tuya UF2");
            int skip=name.contains("_qio_")?APP:0;
            check(d.length>skip+4096&&d.length<=capacity,"Invalid Beken image length");
            int end=Math.min(d.length,skip+END-APP);
            check(skip>0||end==d.length,"Application too large");
            check(le(d,skip)!=-1&&le(d,skip)!=0,"Empty Beken application");
            return new Firmware(APP,Arrays.copyOfRange(d,skip,end));
        }
        check(d.length<=capacity,"Image larger than flash");
        if(chip.equals("esp8266")){
            check((d[0]&255)==0xe9 && d[1]>0 && d[1]<=16 && !name.contains("esp32"),"Expected ESP8266 UART BIN");
            int entry=le(d,4);
            check(entry>=0x40100000 && entry<0x40200000,"Invalid ESP8266 entry point");
            int pos=8,sum=239;
            for(int s=0;s<d[1];s++){
                check(pos<=d.length-8,"Truncated ESP8266 header");
                int len=le(d,pos+4);pos+=8;
                check(len>=0&&len<=d.length-pos,"Invalid ESP8266 segment");
                for(int j=0;j<len;j++)sum^=d[pos++]&255;
            }
            check((pos|15)<d.length&&(d[pos|15]&255)==sum,"Invalid ESP8266 boot checksum");
        }else{
            int base=chip.equals("esp32")||chip.equals("esp32s2")?4096:0;
            check(d.length>65560 && (le(d,32768)&65535)==0x50aa,"Use a merged factory BIN with partition table");
            for(int i:new int[]{base,65536}){
                check((d[i]&255)==233 && (le(d,i+12)&65535)==IDS[idx(chip)],"Wrong chip or missing factory header");
                int segments=d[i+1]&255, pos=i+24, sum=239;
                check(segments>=1&&segments<=16,"Invalid segment count");
                for(int s=0;s<segments;s++){
                    check(pos<=d.length-8,"Truncated segment table");
                    int len=le(d,pos+4);pos+=8;
                    check(len>=0&&len<=d.length-pos,"Truncated ESP image");
                    for(int j=0;j<len;j++)sum^=d[pos++]&255;
                }
                int tail=pos|15;
                check(tail<d.length&&(d[tail]&255)==sum,"Invalid ESP image checksum");
                if(d[i+23]==1){
                    check(tail+33<=d.length,"Missing ESP image digest");
                    try{
                        MessageDigest digest=MessageDigest.getInstance("SHA-256");
                        digest.update(d,i,tail+1-i);
                        check(Arrays.equals(digest.digest(),Arrays.copyOfRange(d,tail+1,tail+33)),"Invalid ESP image digest");
                    }catch(java.security.NoSuchAlgorithmException e){throw new IOException(e);}
                }
                int code=(d[i+3]&255)>>>4;
                check(code<=4 && capacity>=(0x100000<<code),"Flash smaller than image configuration");
            }
        }
        return new Firmware(0,d);
    }
    // LibreTiny Tuya single-slot layout. Keep sparse application ranges and ignore OTA payloads.
    static byte[] uf2(String chip,byte[] d)throws IOException{
        int family=chip.equals("bk7231n")?0x7b3ef230:chip.equals("bk7231t")?0x675a40b0:0x159ac324;
        check(d.length%512==0 && new String(d,36,32,StandardCharsets.US_ASCII).startsWith("generic-"+chip+(chip.equals("bk7238")?"-tuya":"-qfn32-tuya")),"Wrong UF2 board or layout");
        byte[] app=new byte[END-APP];Arrays.fill(app,(byte)255);
        int high=0;boolean use=false,found=false;
        for(int i=0;i<d.length;i+=512){
            int flags=le(d,i+8),addr=le(d,i+12),n=le(d,i+16);
            check(le(d,i)==0x0a324655&&le(d,i+4)==0x9e5d5157&&le(d,i+508)==0x0ab16f30&&
                  le(d,i+20)==i/512&&le(d,i+24)==d.length/512&&le(d,i+28)==family&&n>=0&&n<=476,"Corrupt or incompatible UF2");
            if((flags&1)!=0)continue;
            if((flags&0x8000)!=0){
                int p=i+32+n;
                check(p+4<=i+508 && (le(d,p)>>>8)==0x805946,"Unsupported partition tags");
                use=le(d,p)==0x80594607&&p+7<=i+508&&d[p+4]=='a'&&d[p+5]=='p'&&d[p+6]=='p';
            }
            if(!use)continue;
            check(addr>=high&&addr<=app.length-n&&(found||addr==0),"Invalid application range");
            System.arraycopy(d,i+32,app,addr,n);high=addr+n;found=true;
        }
        check(high==0x118f70&&le(app,high-102)==0x004c4252,"Missing LibreTiny RBL trailer");
        return Arrays.copyOf(app,high);
    }
    // Limit records and key lengths. Never include arbitrary configuration values in the report.
    static final String FUNCTION="(?:relay|led|button|btn|switch|pwm|rl|bt|ch|i2c_sda|i2c_scl|uart_tx|uart_rx|wfst|netled|net_bt|wifi_led|status_led|buzzer_io|remote_io|samp|cf1?|sel|one_wire|pirin|pirsense|reset|backlight|log_rx|log_tx|r|g|b|c|w)";
    static final Pattern PIN=Pattern.compile("(?i)(?<![a-z0-9_])("+FUNCTION+"_?\\d{0,2}(?:_pin(?:_?\\d{1,2})?)?|[a-z][a-z0-9_]{0,23}_pin(?:_?\\d{1,2})?)"
        +"[\"']?\\s{0,12}[:=]\\s{0,12}[\"']?(?:GPIO_?|P)?(\\d{1,2})(?=[\"'\\s,;}\\]\\x00\\xff]|$)");
    static final Pattern NESTED=Pattern.compile("(?i)[\"']("+FUNCTION+"_?\\d{0,2})[\"']\\s*:\\s*\\{[^{}]{0,160}?[\"'](?:pin|gpio)[\"']\\s*:\\s*[\"']?(?:GPIO_?|P)?(\\d{1,2})(?=[\"'\\s,}])");
    static final Pattern CHANNEL=Pattern.compile("(?i)^(?:rl|relay|bt|btn|button|led|pwm|switch|ch)_?(?:pin_?)?(\\d{1,2})(?:_pin)?$");
    static String tuyaRole(String key){
        if(key.startsWith("netled")||key.startsWith("wfst")||key.startsWith("net_led")||key.startsWith("wifi_led"))return "Wi-Fi LED";
        if(key.startsWith("rl")||key.startsWith("relay"))return "Relay";
        if(key.startsWith("bt")||key.contains("button")||key.contains("_bt")||key.startsWith("reset"))return "Button";
        if(key.contains("led")||key.startsWith("backlit")||key.startsWith("backlight"))return "LED";
        if(key.startsWith("pwm"))return "PWM";
        if(key.startsWith("switch"))return "Switch";
        if(key.matches("[rgbcw]_pin"))return "Light "+key.substring(0,1).toUpperCase(Locale.ROOT);
        if(key.startsWith("i2c_"))return key.startsWith("i2c_sda")?"I²C SDA":"I²C SCL";
        if(key.startsWith("uart_")||key.startsWith("log_"))return key.contains("rx")?"UART RX":"UART TX";
        if(key.startsWith("bz_")||key.startsWith("buzzer"))return "Buzzer";
        if(key.startsWith("samp"))return "ADC";
        if(key.startsWith("one_wire"))return "1-Wire";
        if(key.startsWith("pir"))return "PIR";
        if(key.matches("(cf1?|sel)(_pin)*"))return "Meter "+key.split("_")[0].toUpperCase(Locale.ROOT);
        return "GPIO";
    }
    static void tuyaFields(String text,Set<String> hits){
        for(Pattern pattern:new Pattern[]{PIN,NESTED}){
            Matcher m=pattern.matcher(text);
            while(hits.size()<100&&m.find()){
                String key=m.group(1).toLowerCase(Locale.ROOT);
                if(key.matches("[rgbcw]")||key.contains("password")||key.contains("secret")||key.contains("token"))continue;
                int pin=Integer.parseInt(m.group(2));
                if(pin>48)continue;
                Matcher channel=CHANNEL.matcher(key);
                String ch=channel.matches()?"  ·  CH "+channel.group(1):"";
                hits.add("P"+pin+"  →  "+tuyaRole(key)+ch+"  ("+key+")");
            }
        }
    }
    static final String[] ROLES=("None Relay Relay_n Button Button_n LED LED_n PWM WiFi_LED WiFi_LED_n ToggleAll ToggleAll_n "+
        "Input Input_n Toggle InputNoPullUp InputNoPullUp_n BL0937_SEL BL0937_CF BL0937_CF1 ADC SM2135_DAT SM2135_CLK "+
        "BP5758D_DAT BP5758D_CLK BP1658CJ_DAT BP1658CJ_CLK PWM_n IR_RX IR_TX NextColour NextColour_n NextDimmer NextDimmer_n High Low").split(" ");
    static byte cfgChecksum(byte[] d,int pos,int len){
        // Beken OpenBeken CFG v1–4 uses signed 8-bit shifts.
        byte crc=0;
        for(int i=pos+4;i<pos+len;i++){
            int v=d[i];
            for(int bit=0;bit<8;bit++){
                boolean mix=((crc^v)&1)!=0;
                crc=(byte)((crc>>1)^(mix?0x8c:0));v>>=1;
            }
        }
        return crc;
    }
    static void openBeken(byte[] d,Set<String> hits){
        for(int p=0;p<=d.length-2016&&hits.size()<100;p++){
            if(d[p]!='C'||d[p+1]!='F'||d[p+2]!='G')continue;
            int version=le(d,p+4),len=version==4?3584:2016;
            if(version<1||version>4||p+len>d.length||cfgChecksum(d,p,len)!=d[p+3])continue;
            for(int pin=0;pin<32;pin++){
                int role=d[p+0x33e+pin]&255,ch=d[p+0x35e+pin]&255;
                if(role==0||role==255)continue;
                String name=role<ROLES.length?ROLES[role]:"Role "+role;
                hits.add("P"+pin+"  →  "+name+"  ·  CH "+ch+"  (OpenBeken)");
            }
        }
    }
    static String pins(byte[] d){
        Set<String> hits=new LinkedHashSet<>();
        openBeken(d,hits);
        for(int i=0;i<d.length&&hits.size()<100;i+=65536){
            int start=Math.max(0,i-1);
            String raw=new String(d,start,Math.min(66048,d.length-start),StandardCharsets.ISO_8859_1);
            if(raw.indexOf(':')<0&&raw.indexOf('=')<0)continue;
            String text=raw.replace("\\\"","\"").replace("\\n","\n");
            tuyaFields(text,hits);
            if(raw.contains("\u0000:\u0000")||raw.contains("\u0000=\u0000")){
                int offset=start%2;
                tuyaFields(new String(d,start+offset,raw.length()-offset,StandardCharsets.UTF_16LE),hits);
            }
        }
        return hits.isEmpty()?"No readable pin assignments found. Encrypted or proprietary layouts require an exported configuration.":String.join("\n",hits);
    }
}

