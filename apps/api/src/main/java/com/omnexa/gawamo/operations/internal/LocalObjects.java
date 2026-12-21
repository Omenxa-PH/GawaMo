package com.omnexa.gawamo.operations.internal;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import io.minio.*;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;
import static com.omnexa.gawamo.shared.web.Failure.unavailable;

@Component
class LocalObjects implements AutoCloseable {
    private static final String BUCKET="gawamo-private";
    private final MinioClient client;
    private final int scanPort;

    LocalObjects(Environment env) {
        String user=env.getProperty("APP_OBJECT_USER","");
        String password=env.getProperty("APP_OBJECT_PASSWORD","");
        boolean local=Set.of("local","test").contains(env.getProperty("app.env"));
        client=local && !user.isBlank() && !password.isBlank()
                ? MinioClient.builder().region("ap-southeast-1").endpoint("http://127.0.0.1:"+env.getProperty("APP_OBJECT_PORT",Integer.class,59000))
                    .credentials(user,password).build() : null;
        scanPort=env.getProperty("APP_SCAN_PORT",Integer.class,53310);
    }

    synchronized void ready() {
        if (client==null) throw unavailable();
        try {
            if (!client.bucketExists(BucketExistsArgs.builder().bucket(BUCKET).build()))
                client.makeBucket(MakeBucketArgs.builder().locationConstraint("ap-southeast-1").bucket(BUCKET).build());
        } catch (Exception error) { throw unavailable(); }
    }

    void put(String key,byte[] data) {
        try {
            client.putObject(PutObjectArgs.builder().bucket(BUCKET).object(key)
                    .stream(new ByteArrayInputStream(data),(long)data.length,-1L).contentType("application/octet-stream").build());
        } catch (Exception error) { throw unavailable(); }
    }

    byte[] get(String key,int length) {
        if (client==null) throw unavailable();
        try (var data=client.getObject(GetObjectArgs.builder().bucket(BUCKET).object(key).build())) {
            return data.readNBytes(length+1);
        } catch (Exception error) { throw unavailable(); }
    }

    void delete(String key) {
        if (client==null) throw unavailable();
        try {
            client.removeObject(RemoveObjectArgs.builder().bucket(BUCKET).object(key).build());
        } catch (Exception error) { throw unavailable(); }
    }

    String scan(byte[] data) {
        try (Socket socket=new Socket()) {
            socket.connect(new InetSocketAddress("127.0.0.1",scanPort),1500);
            socket.setSoTimeout(10000);
            var out=new DataOutputStream(socket.getOutputStream());
            out.writeBytes("zINSTREAM\0");
            for (int offset=0;offset<data.length;offset+=65536) {
                int length=Math.min(65536,data.length-offset);
                out.writeInt(length);
                out.write(data,offset,length);
            }
            out.writeInt(0);
            out.flush();
            var input=socket.getInputStream();
            var reply=new ByteArrayOutputStream();
            while (reply.size()<512) {
                int b=input.read();
                if (b<0) break;
                if (b==0) {
                    String result=reply.toString(StandardCharsets.US_ASCII);
                    if (result.equals("stream: OK")) return "CLEAN";
                    if (result.startsWith("stream: ") && result.endsWith(" FOUND")) return "REJECTED";
                    break;
                }
                reply.write(b);
            }
        } catch (IOException ignored) {
            // Transport failure never promotes an upload.
        }
        return "PENDING";
    }

    @Override public void close() throws Exception { if (client!=null) client.close(); }
}
