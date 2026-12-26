package org.lobobrowser.test;

import java.net.URL;
import java.security.Policy;
import java.util.Locale;

import org.lobobrowser.ua.NetworkRequest;
import org.lobobrowser.ua.UserAgentContext;

/**
 * Lightweight, offline {@link UserAgentContext} fake for unit tests.
 * Disables scripting, CSS loading, cookies, and all network requests by default.
 */
public class FakeUserAgentContext implements UserAgentContext {

  private boolean scriptingEnabled;
  private boolean externalCSSEnabled;
  private boolean internalCSSEnabled;
  private float fontScale = 1.0f;
  private int minimumFontSize = DEFAULT_MINIMUM_FONT_SIZE;

  public FakeUserAgentContext() {
    this(false, false, false);
  }

  public FakeUserAgentContext(
      final boolean scriptingEnabled,
      final boolean internalCSSEnabled,
      final boolean externalCSSEnabled) {
    this.scriptingEnabled = scriptingEnabled;
    this.internalCSSEnabled = internalCSSEnabled;
    this.externalCSSEnabled = externalCSSEnabled;
  }

  public FakeUserAgentContext withScriptingEnabled(final boolean enabled) {
    this.scriptingEnabled = enabled;
    return this;
  }

  public void setScriptingEnabled(final boolean enabled) {
    this.scriptingEnabled = enabled;
  }

  public FakeUserAgentContext withInternalCSSEnabled(final boolean enabled) {
    this.internalCSSEnabled = enabled;
    return this;
  }

  public void setInternalCSSEnabled(final boolean enabled) {
    this.internalCSSEnabled = enabled;
  }

  public FakeUserAgentContext withExternalCSSEnabled(final boolean enabled) {
    this.externalCSSEnabled = enabled;
    return this;
  }

  public void setExternalCSSEnabled(final boolean enabled) {
    this.externalCSSEnabled = enabled;
  }

  public FakeUserAgentContext withFontScale(final float scale) {
    this.fontScale = scale;
    return this;
  }

  public void setFontScale(final float scale) {
    this.fontScale = scale;
  }

  public FakeUserAgentContext withMinimumFontSize(final int minSizePx) {
    this.minimumFontSize = minSizePx;
    return this;
  }

  public void setMinimumFontSize(final int minSizePx) {
    this.minimumFontSize = minSizePx;
  }

  @Override
  public boolean isRequestPermitted(final Request request) {
    return false;
  }

  @Override
  public NetworkRequest createHttpRequest() {
    throw new UnsupportedOperationException("Network requests are not supported in FakeUserAgentContext");
  }

  @Override
  public String getAppCodeName() {
    return "gngr";
  }

  @Override
  public String getAppName() {
    return "gngr";
  }

  @Override
  public String getAppVersion() {
    return "1.0";
  }

  @Override
  public String getAppMinorVersion() {
    return "0";
  }

  @Override
  public String getBrowserLanguage() {
    return Locale.ENGLISH.getLanguage();
  }

  @Override
  public boolean isCookieEnabled() {
    return false;
  }

  @Override
  public boolean isScriptingEnabled() {
    return this.scriptingEnabled;
  }

  @Override
  public boolean isExternalCSSEnabled() {
    return this.externalCSSEnabled;
  }

  @Override
  public boolean isInternalCSSEnabled() {
    return this.internalCSSEnabled;
  }

  @Override
  public String getPlatform() {
    return "test";
  }

  @Override
  public String getUserAgent() {
    return "gngr-test/1.0";
  }

  @Override
  public String getCookie(final URL url) {
    return "";
  }

  @Override
  public void setCookie(final URL url, final String cookieSpec) {
  }

  @Override
  public Policy getSecurityPolicy() {
    return null;
  }

  @Override
  public int getScriptingOptimizationLevel() {
    return -1;
  }

  @Override
  public boolean isMedia(final String mediaName) {
    return "screen".equalsIgnoreCase(mediaName) || "all".equalsIgnoreCase(mediaName);
  }

  @Override
  public String getVendor() {
    return "gngr";
  }

  @Override
  public String getProduct() {
    return "gngr";
  }

  @Override
  public float getFontScale() {
    return this.fontScale;
  }

  @Override
  public int getMinimumFontSize() {
    return this.minimumFontSize;
  }
}
