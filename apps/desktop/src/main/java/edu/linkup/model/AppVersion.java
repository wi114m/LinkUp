package edu.linkup.model;

public class AppVersion {
    private String version;
    private String releaseNotes;
    private String downloadUrl;
    private boolean isCritical;

    public AppVersion(String version, String releaseNotes, String downloadUrl, boolean isCritical) {
        this.version = version;
        this.releaseNotes = releaseNotes;
        this.downloadUrl = downloadUrl;
        this.isCritical = isCritical;
    }

    public String getVersion() { return version; }
    public String getReleaseNotes() { return releaseNotes; }
    public String getDownloadUrl() { return downloadUrl; }
    public boolean isCritical() { return isCritical; }
}