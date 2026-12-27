package af.shizuku.poc.core;

/** 终端会话抽象：真实进程与演示回放共用同一套 UI。 */
public interface Session {

    int KIND_NORMAL = 0;
    int KIND_DIM = 1;
    int KIND_OK = 2;
    int KIND_ERR = 3;
    int KIND_ECHO = 4;

    interface Listener {
        void onLine(String text, int kind);
        void onExit(int code);
        void onFail(String reason);
    }

    void start(Listener l);

    void send(String line);

    void close();
}
