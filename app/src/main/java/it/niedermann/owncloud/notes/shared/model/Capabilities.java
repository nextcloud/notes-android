/*
 * Nextcloud Notes - Android Client
 *
 * SPDX-FileCopyrightText: 2020-2024 Nextcloud GmbH and Nextcloud contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package it.niedermann.owncloud.notes.shared.model;

import android.graphics.Color;

import androidx.annotation.ColorInt;
import androidx.annotation.Nullable;
import androidx.room.Entity;
import androidx.room.Ignore;
import androidx.room.PrimaryKey;

import com.owncloud.android.lib.resources.shares.OCShare;

import java.io.Serializable;

@Entity(tableName = "capabilities")
public class Capabilities implements Serializable {
    @PrimaryKey
    public int id = 1;

    /**
     * 30(Major) .0(Minor). 5(Micro)
     */
    private String nextcloudMajorVersion = null;
    private String nextcloudMinorVersion = null;
    private String nextcloudMicroVersion = null;

    private boolean federationShare = false;

    private String apiVersion = null;
    @ColorInt
    private int color = -16743735; // #0082C9
    @ColorInt
    private int textColor = Color.WHITE;
    @Nullable
    private String eTag;

    private boolean directEditingAvailable;

    private boolean publicPasswordEnforced;
    private boolean askForOptionalPassword;
    private boolean isReSharingAllowed;
    private int defaultPermission = OCShare.NO_PERMISSION;
    private Boolean userStatusSupportsBusy = null;
    @Ignore
    private boolean userStatusAvailable = false;

    public boolean isReSharingAllowed() {
        return isReSharingAllowed;
    }

    public void setReSharingAllowed(boolean value) {
        this.isReSharingAllowed = value;
    }

    public boolean getPublicPasswordEnforced() {
        return publicPasswordEnforced;
    }

    public void setPublicPasswordEnforced(boolean value) {
        this.publicPasswordEnforced = value;
    }

    public int getDefaultPermission() {
        return defaultPermission;
    }

    public void setDefaultPermission(int value) {
        this.defaultPermission = value;
    }

    public boolean getAskForOptionalPassword() {
        return askForOptionalPassword;
    }

    public void setAskForOptionalPassword(boolean value) {
        this.askForOptionalPassword = value;
    }

    public void setApiVersion(String apiVersion) {
        this.apiVersion = apiVersion;
    }

    public String getApiVersion() {
        return apiVersion;
    }

    @Nullable
    public String getETag() {
        return eTag;
    }

    @Nullable
    public String getNextcloudMajorVersion() {
        return nextcloudMajorVersion;
    }

    @Nullable
    public String getNextcloudMinorVersion() {
        return nextcloudMinorVersion;
    }

    @Nullable
    public String getNextcloudMicroVersion() {
        return nextcloudMicroVersion;
    }

    public void setNextcloudMajorVersion(@Nullable String nextcloudMajorVersion) {
        this.nextcloudMajorVersion = nextcloudMajorVersion;
    }

    public void setNextcloudMinorVersion(@Nullable String nextcloudMinorVersion) {
        this.nextcloudMinorVersion = nextcloudMinorVersion;
    }

    public void setNextcloudMicroVersion(@Nullable String nextcloudMicroVersion) {
        this.nextcloudMicroVersion = nextcloudMicroVersion;
    }

    public boolean getFederationShare() {
        return federationShare;
    }

    public void setFederationShare(boolean value) {
        this.federationShare = value;
    }

    public void setETag(@Nullable String eTag) {
        this.eTag = eTag;
    }

    public int getColor() {
        return color;
    }

    public void setColor(@ColorInt int color) {
        this.color = color;
    }

    public int getTextColor() {
        return textColor;
    }

    public void setTextColor(@ColorInt int textColor) {
        this.textColor = textColor;
    }

    public boolean isDirectEditingAvailable() {
        return directEditingAvailable;
    }

    public void setDirectEditingAvailable(boolean directEditingAvailable) {
        this.directEditingAvailable = directEditingAvailable;
    }

    public boolean isUserStatusAvailable() {
        return userStatusAvailable;
    }

    public void setUserStatusAvailable(boolean userStatusAvailable) {
        this.userStatusAvailable = userStatusAvailable;
    }

    public boolean isUserStatusSupportsBusy() {
        return userStatusSupportsBusy != null && userStatusSupportsBusy;
    }

    public void setUserStatusSupportsBusy(boolean value) {
        userStatusSupportsBusy = value;
    }

    @Override
    public String toString() {
        return "Capabilities{" +
                "apiVersion='" + apiVersion + '\'' +
                ", nextcloudMajorVersion='" + nextcloudMajorVersion + '\'' +
                ", nextcloudMinorVersion='" + nextcloudMinorVersion + '\'' +
                ", nextcloudMicroVersion='" + nextcloudMicroVersion + '\'' +
                ", federationShare=" + federationShare +
                ", publicPasswordEnforced=" + publicPasswordEnforced +
                ", askForOptionalPassword=" + askForOptionalPassword +
                ", color=" + color +
                ", textColor=" + textColor +
                ", eTag='" + eTag + '\'' +
                ", hasDirectEditing=" + directEditingAvailable +
                ", userStatusSupportsBusy=" + userStatusSupportsBusy +
                '}';
    }
}
