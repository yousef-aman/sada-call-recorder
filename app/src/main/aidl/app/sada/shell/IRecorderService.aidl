package app.sada.shell;

interface IRecorderService {
    int start(in ParcelFileDescriptor output, String apkPath, String audioSource, int bitRate) = 1;
    long stop() = 2;
    boolean isRecording() = 3;
    String ping() = 4;
    void exit() = 5;
}
