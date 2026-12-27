package af.shizuku.poc.core;

import android.os.ParcelFileDescriptor;

import java.io.InputStream;
import java.io.OutputStream;

import moe.shizuku.server.IRemoteProcess;

/**
 * 由 Shizuku 服务端 fork 出来的进程。命令以服务端身份运行（ADB 启动时是 shell/2000，
 * root 启动时是 root/0），因此可以连上 cmd_skt、也能写 /sdcard/Download。
 */
public class RemoteSession extends StreamSession {

    private final IRemoteProcess proc;
    private ParcelFileDescriptor stdinFd;
    private ParcelFileDescriptor stdoutFd;

    public RemoteSession(IRemoteProcess proc) {
        this.proc = proc;
    }

    @Override
    protected void open() throws Exception {
        stdoutFd = proc.getInputStream();
        stdinFd = proc.getOutputStream();
        InputStream in = new ParcelFileDescriptor.AutoCloseInputStream(stdoutFd);
        OutputStream out = new ParcelFileDescriptor.AutoCloseOutputStream(stdinFd);
        bind(in, out);

        // stderr 单独一路：cli64 的 "create RET_FILE failed"、
        // link64 的 "CANNOT LINK EXECUTABLE" 都在这里
        ParcelFileDescriptor err = proc.getErrorStream();
        if (err != null) {
            bindErr(new ParcelFileDescriptor.AutoCloseInputStream(err));
        }
    }

    @Override
    protected int waitFor() {
        try {
            return proc.waitFor();
        } catch (Throwable e) {
            return -1;
        }
    }

    @Override
    protected void kill() {
        try {
            proc.destroy();
        } catch (Throwable ignored) {
        }
    }

    @Override
    protected boolean alive() {
        try {
            return proc.alive();
        } catch (Throwable e) {
            return false;
        }
    }
}
