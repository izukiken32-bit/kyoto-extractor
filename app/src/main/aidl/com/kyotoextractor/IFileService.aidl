package com.kyotoextractor;

import android.os.ParcelFileDescriptor;

interface IFileService {
    String[] scanDownloads();
    void copyValidatedMp4(String sourcePath, in ParcelFileDescriptor destination);
    String accessStatus();
}
