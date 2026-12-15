package com.xgif.extractor;
import android.content.*;
import android.database.*;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import java.io.*;

public class GifProvider extends ContentProvider {
    @Override public boolean onCreate(){return true;}
    private File file(Uri uri) throws FileNotFoundException {
        String name=uri.getLastPathSegment();
        if("update.apk".equals(name)){File f=new File(new File(getContext().getCacheDir(),"outputs"),name);if(!f.isFile())throw new FileNotFoundException();return f;}
        if(name==null || !name.matches("[a-f0-9-]{36}\\.gif")) throw new FileNotFoundException();
        File f=new File(new File(getContext().getCacheDir(),"outputs"),name);
        if(!f.isFile()) throw new FileNotFoundException(); return f;
    }
    @Override public String getType(Uri u){return "update.apk".equals(u.getLastPathSegment())?"application/vnd.android.package-archive":"image/gif";}
    @Override public ParcelFileDescriptor openFile(Uri u,String mode)throws FileNotFoundException{
        if(!"r".equals(mode))throw new FileNotFoundException();return ParcelFileDescriptor.open(file(u),ParcelFileDescriptor.MODE_READ_ONLY);
    }
    @Override public Cursor query(Uri u,String[] p,String s,String[] a,String sort){
        String[] cols=p==null?new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE}:p;
        MatrixCursor c=new MatrixCursor(cols);try{File f=file(u);Object[] row=new Object[cols.length];for(int i=0;i<cols.length;i++){if(OpenableColumns.DISPLAY_NAME.equals(cols[i]))row[i]=u.getQueryParameter("name")==null?"animation.gif":u.getQueryParameter("name");else if(OpenableColumns.SIZE.equals(cols[i]))row[i]=f.length();}c.addRow(row);}catch(FileNotFoundException ignored){}return c;
    }
    @Override public Uri insert(Uri u,ContentValues v){throw new UnsupportedOperationException();}
    @Override public int update(Uri u,ContentValues v,String s,String[] a){throw new UnsupportedOperationException();}
    @Override public int delete(Uri u,String s,String[] a){throw new UnsupportedOperationException();}
}
