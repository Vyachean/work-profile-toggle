package io.github.vyachean.workprofiletoggle;

interface IPermissionGrantService {
    // Transaction code reserved by Shizuku for stopping a user service.
    void destroy() = 16777114;

    // Returns an empty string on success, otherwise what the command reported.
    String grantQuietModePermission(int userId) = 1;
}
