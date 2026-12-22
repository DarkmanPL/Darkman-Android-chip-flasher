package io.darkman.flash;

import java.io.IOException;

final class Boot {
    interface Lines {
        void dtr(boolean value)throws IOException;
        void rts(boolean value)throws IOException;
        void waitMs(int ms)throws InterruptedException;
    }
    static void enter(Lines p,boolean nativeUsb)throws Exception{
        if(nativeUsb){
            p.rts(false);p.dtr(false);p.waitMs(100);
            p.dtr(true);p.rts(false);p.waitMs(100);
            p.rts(true);p.dtr(false);p.rts(true);p.waitMs(100);
            p.dtr(false);p.rts(false);p.waitMs(250);
        }else{
            p.dtr(false);p.rts(true);p.waitMs(100);
            p.dtr(true);p.rts(false);p.waitMs(80);
            p.dtr(false);p.waitMs(80);
        }
    }
}
