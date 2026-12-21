package com.omnexa.gawamo.operations.internal;

import java.io.*;
import java.awt.Color;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.function.BooleanSupplier;
import java.util.regex.Pattern;
import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import com.omnexa.gawamo.shared.*;
import com.omnexa.gawamo.shared.web.Failure;
import static com.omnexa.gawamo.shared.security.Secrets.*;
import static com.omnexa.gawamo.shared.web.Failure.*;

@Service
class AssetService implements PrivateAssets {
    private final JdbcTemplate db;
    private final LocalObjects objects;
    private final TransactionTemplate tx;
    private final Audit audit;
    private final ObjectProvider<Reference> references;
    record Stored(Asset asset,UUID owner,String key,String purpose,byte[] checksum) {}

    AssetService(JdbcTemplate db,LocalObjects objects,TransactionTemplate tx,Audit audit,ObjectProvider<Reference> references) {
        this.db=db;
        this.objects=objects;
        this.tx=tx;
        this.audit=audit;
        this.references=references;
    }

    // Only simple, single-revision PDFs with a traditional cross-reference table are accepted locally.
    private static final Pattern PDF_HEADER=Pattern.compile("\\A%PDF-(?:1\\.[0-7]|2\\.0)[\\r\\n]");
    private static final Pattern PDF_END=Pattern.compile("startxref\\s{1,32}([0-9]{1,8})\\s{1,32}%%EOF\\s{0,32}\\z");
    private static final Pattern UNSAFE_PDF=Pattern.compile(
            "/(JavaScript|JS|Launch|OpenAction|AA|RichMedia|EmbeddedFile|Encrypt|XFA|ObjStm|URI|SubmitForm|GoToR|Prev)|#[a-fA-F0-9]{2}");

    private static boolean simplePdf(byte[] data) {
        String pdf=new String(data,StandardCharsets.ISO_8859_1);
        var end=PDF_END.matcher(pdf);
        if (!PDF_HEADER.matcher(pdf).find() || !end.find()) return false;
        int offset=Integer.parseInt(end.group(1));
        int trailer=pdf.lastIndexOf("trailer",end.start());
        return offset>0 && offset<trailer && pdf.startsWith("xref",offset)
                && pdf.indexOf("/Root",trailer)>trailer && pdf.contains("/Catalog") && pdf.contains("/Pages")
                && pdf.indexOf("%%EOF")==pdf.lastIndexOf("%%EOF") && !UNSAFE_PDF.matcher(pdf).find();
    }

    static boolean validContent(String purpose,String type,byte[] data) {
        if ("application/pdf".equals(type) && "VERIFICATION".equals(purpose)) return simplePdf(data);
        if (data.length<12) return false;
        if ("image/png".equals(type)) {
            // Zero-length IEND chunk including its fixed CRC, with no trailing bytes.
            if (!Arrays.equals(data,data.length-12,data.length,
                    HexFormat.of().parseHex("0000000049454e44ae426082"),0,12)) return false;
        } else if (!"image/jpeg".equals(type) || data[data.length-2]!=(byte)0xff || data[data.length-1]!=(byte)0xd9) {
            return false;
        }
        try (var stream=new MemoryCacheImageInputStream(new ByteArrayInputStream(data))) {
            var readers=ImageIO.getImageReaders(stream);
            if (!readers.hasNext()) return false;
            var reader=readers.next();
            try {
                reader.setInput(stream,true,true);
                if (!type.equalsIgnoreCase("image/"+reader.getFormatName()) ||
                        (long)reader.getWidth(0)*reader.getHeight(0)>12_000_000L) return false;
                return reader.read(0)!=null;
            } finally { reader.dispose(); }
        } catch (IOException | RuntimeException failure) { return false; }
    }

    public Asset upload(UUID owner,String purpose,String type,byte[] data) {
        check(purpose!=null && Set.of("VERIFICATION","PROFILE","OFFERING").contains(purpose));
        if (data.length>10485760) throw new Failure(413,"FILE_TOO_LARGE");
        if (!validContent(purpose,type,data)) throw new Failure(415,"UNSUPPORTED_MEDIA");
        objects.ready();
        UUID id=UUID.randomUUID();
        String key=token();
        tx.executeWithoutResult(s -> {
            db.queryForList("SELECT pg_advisory_xact_lock(?)",owner.getMostSignificantBits());
            if (db.queryForObject("""
                    SELECT count(*)>=20 OR coalesce(sum(byte_size),0)+?>52428800 FROM operations.assets
                    WHERE owner_user_id=? AND deleted_at IS NULL
                    """,Boolean.class,data.length,owner)) throw new Failure(429,"RATE_LIMITED");
            db.update("""
                    INSERT INTO operations.assets(id,owner_user_id,storage_key,media_type,byte_size,purpose,checksum)
                    VALUES(?,?,?,?,?,?,?)
                    """,id,owner,key,type,data.length,purpose,hash(data));
        });
        try {
            objects.put(key,data);
        } catch (Failure failure) {
            db.update("UPDATE operations.assets SET deleted_at=now(),updated_at=now(),version=version+1 WHERE id=?",id);
            throw failure;
        }
        String result=objects.scan(data);
        byte[] jpeg="CLEAN".equals(result) && !"VERIFICATION".equals(purpose) ? safeJpeg(data) : null;
        boolean derivativeClean=jpeg!=null && "CLEAN".equals(objects.scan(jpeg));
        tx.executeWithoutResult(s -> {
            int changed=db.update("""
                    UPDATE operations.assets SET scan_status=?,version=version+1,updated_at=now()
                    WHERE id=? AND scan_status='PENDING' AND deleted_at IS NULL
                    """,result,id);
            if (changed==1 && derivativeClean) {
                db.update("INSERT INTO operations.image_derivatives(asset_id,jpeg) VALUES(?,?)",id,jpeg);
            }
        });
        return new Asset(id,result,type,data.length);
    }

    // Encode only the pixels from a previously validated image. Never copy input metadata.
    private static byte[] safeJpeg(byte[] data) {
        try (var input=new MemoryCacheImageInputStream(new ByteArrayInputStream(data));
             var output=new ByteArrayOutputStream()) {
            var reader=ImageIO.getImageReaders(input).next();
            BufferedImage source;
            try {
                reader.setInput(input,true,true);
                source=reader.read(0);
            } finally { reader.dispose(); }
            double scale=Math.min(1.0,1200.0/Math.max(source.getWidth(),source.getHeight()));
            var resized=new BufferedImage(Math.max(1,(int)(source.getWidth()*scale)),
                    Math.max(1,(int)(source.getHeight()*scale)),BufferedImage.TYPE_INT_RGB);
            var graphics=resized.createGraphics();
            try {
                graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                graphics.drawImage(source,0,0,resized.getWidth(),resized.getHeight(),Color.WHITE,null);
            } finally { graphics.dispose(); }
            return ImageIO.write(resized,"jpeg",output) && output.size()<=2097152 ? output.toByteArray() : null;
        } catch (IOException | RuntimeException failure) { return null; }
    }

    private Stored lookup(UUID user,UUID id,boolean reviewer,boolean lock) {
        if (id==null) throw invalid();
        return db.query("""
                SELECT * FROM operations.assets WHERE id=? AND deleted_at IS NULL AND visibility='PRIVATE'
                AND (owner_user_id=? OR (? AND purpose='VERIFICATION'))
                """+(lock?" FOR UPDATE":""),(r,n) -> new Stored(
                new Asset(id,r.getString("scan_status"),r.getString("media_type"),r.getLong("byte_size")),
                r.getObject("owner_user_id",UUID.class),r.getString("storage_key"),r.getString("purpose"),
                r.getBytes("checksum")),id,user,reviewer).stream().findFirst().orElseThrow(Failure::missing);
    }

    public Asset status(UUID user,UUID id,boolean reviewer) {
        return lookup(user,id,reviewer,false).asset();
    }

    public Content read(UUID user,UUID id,boolean reviewer) {
        Stored stored=tx.execute(s -> {
            Stored ref=lookup(user,id,reviewer,true);
            if (!"CLEAN".equals(ref.asset().scanStatus())) throw missing();
            audit.record(user,"ASSET_READ","ASSET",id,null);
            return ref;
        });
        byte[] data=objects.get(stored.key(),(int)stored.asset().byteSize());
        if (data.length!=stored.asset().byteSize() || !MessageDigest.isEqual(stored.checksum(),hash(data))) throw unavailable();
        return new Content(stored.asset().mediaType(),data);
    }

    public void requireClean(UUID owner,UUID id,String purpose) {
        Stored stored=lookup(owner,id,false,true);
        if (!stored.purpose().equals(purpose)) throw missing();
        if (!stored.asset().scanStatus().equals("CLEAN")) throw conflict();
    }

    public void requireDerivative(UUID owner,UUID id,String purpose) {
        requireClean(owner,id,purpose);
        if (!db.queryForObject("SELECT EXISTS(SELECT FROM operations.image_derivatives WHERE asset_id=?)",
                Boolean.class,id)) throw conflict();
    }

    public Content derivative(UUID id) {
        return db.query("""
                SELECT d.jpeg FROM operations.image_derivatives d JOIN operations.assets a ON a.id=d.asset_id
                WHERE a.id=? AND a.scan_status='CLEAN' AND a.deleted_at IS NULL AND a.purpose IN ('OFFERING','PROFILE')
                """,(r,n) -> new Content("image/jpeg",r.getBytes("jpeg")),id)
                .stream().findFirst().orElseThrow(Failure::missing);
    }

    public void remove(UUID user,UUID id,BooleanSupplier referenced) {
        String key=tx.execute(s -> {
            Stored stored=lookup(user,id,false,true);
            if (referenced.getAsBoolean() || references.orderedStream().anyMatch(ref -> ref.references(id))) throw conflict();
            db.update("DELETE FROM operations.image_derivatives WHERE asset_id=?",id);
            db.update("UPDATE operations.assets SET deleted_at=now(),updated_at=now(),version=version+1 WHERE id=?",id);
            audit.record(user,"ASSET_REMOVED","ASSET",id,null);
            return stored.key();
        });
        objects.delete(key);
    }
}
