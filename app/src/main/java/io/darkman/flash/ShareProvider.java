package io.darkman.flash;

import android.content.*;
import android.database.*;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import java.io.*;
import java.util.UUID;

public final class ShareProvider extends ContentProvider {
    static final String AUTH="pl.darkman.flasher.files";
    static final long TTL=3600000L;
    static File folder(Context c){return new File(c.getCacheDir(),"shares");}
    static void clean(Context c){
        File[] list=folder(c).listFiles();
        if(list!=null)for(File f:list)if(System.currentTimeMillis()-f.lastModified()>TTL)f.delete();
    }
    static Uri snapshot(Context c,File source)throws IOException{
        clean(c);
        File base=folder(c);
        if(!base.isDirectory()&&!base.mkdirs())throw new IOException("Cannot create share cache");
        String token=UUID.randomUUID().toString();
        java.nio.file.Files.copy(source.toPath(),new File(base,token).toPath());
        return new Uri.Builder().scheme("content").authority(AUTH).appendPath(token).appendPath(source.getName()).build();
    }
    public boolean onCreate(){clean(getContext());return true;}
    private File resolve(Uri u){
        if(!AUTH.equals(u.getAuthority())||u.getPathSegments().size()!=2)throw new SecurityException();
        String id=u.getPathSegments().get(0);
        if(!id.matches("[a-f0-9-]{36}"))throw new SecurityException();
        File file=new File(folder(getContext()),id);
        if(!file.isFile()||System.currentTimeMillis()-file.lastModified()>TTL)throw new SecurityException("Expired share");
        return file;
    }
    public String getType(Uri u){return u.getLastPathSegment().endsWith(".txt")?"text/plain":"application/octet-stream";}
    public ParcelFileDescriptor openFile(Uri u,String mode)throws FileNotFoundException {
        if(!"r".equals(mode))throw new SecurityException();
        return ParcelFileDescriptor.open(resolve(u),ParcelFileDescriptor.MODE_READ_ONLY);
    }
    public Cursor query(Uri u,String[] cols,String selection,String[] args,String sort){
        File file=resolve(u);
        if(cols==null)cols=new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE};
        MatrixCursor c=new MatrixCursor(cols);
        MatrixCursor.RowBuilder row=c.newRow();
        for(String col:cols){
            if(OpenableColumns.SIZE.equals(col))row.add(file.length());
            else if(OpenableColumns.DISPLAY_NAME.equals(col))row.add(u.getLastPathSegment());
            else row.add(null);
        }
        return c;
    }
    public Uri insert(Uri u,ContentValues v){throw new UnsupportedOperationException();}
    public int update(Uri u,ContentValues v,String s,String[] a){throw new UnsupportedOperationException();}
    public int delete(Uri u,String s,String[] a){throw new UnsupportedOperationException();}
}
