import java.nio.file.Path;

/** Check that the build host can load the bundled dependencies in the client's load order. */
class CheckNative {
    public static void main(String[] args) throws Exception {
        Path bundle = Path.of(args[0]).toRealPath();
        for (String name : new String[]{"livekit_ffi", "livekit", "yoichat"}) {
            System.load(bundle.resolve(System.mapLibraryName(name)).toString());
        }
        System.out.println("Loaded native libraries for " + bundle.getFileName());
    }
}
