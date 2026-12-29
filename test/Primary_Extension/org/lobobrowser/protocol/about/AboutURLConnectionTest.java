/*
    GNU LESSER GENERAL PUBLIC LICENSE
    Copyright (C) 2026 gngrOrg

    This library is free software; you can redistribute it and/or
    modify it under the terms of the GNU Lesser General Public
    License as published by the Free Software Foundation; either
    version 2.1 of the License, or (at your option) any later version.

    This library is distributed in the hope that it will be useful,
    but WITHOUT ANY WARRANTY; without even the implied warranty of
    MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the GNU
    Lesser General Public License for more details.

    You should have received a copy of the GNU Lesser General Public
    License along with this library; if not, write to the Free Software
    Foundation, Inc., 51 Franklin St, Fifth Floor, Boston, MA  02110-1301  USA
 */
package org.lobobrowser.protocol.about;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.URL;
import java.net.URLConnection;
import java.net.URLStreamHandler;
import java.nio.charset.StandardCharsets;
import java.util.Properties;

import org.junit.jupiter.api.Test;
import org.lobobrowser.main.PlatformInit;

class AboutURLConnectionTest {

  private static String readAbout(final String path) throws IOException {
    final URLStreamHandler stubHandler = new URLStreamHandler() {
      @Override
      protected URLConnection openConnection(final URL u) {
        return new AboutURLConnection(u);
      }
    };
    final URL url = new URL("about", null, -1, path, stubHandler);
    try (var in = new AboutURLConnection(url).getInputStream()) {
      return new String(in.readAllBytes(), StandardCharsets.UTF_8);
    }
  }

  @Test
  void welcomeMessageFormatsVersionBannerAndCssPercentages() {
    final Properties props = new Properties();
    props.setProperty(PlatformInit.RELEASE_VERSION_STRING, "0.4.0");
    props.setProperty(PlatformInit.RELEASE_VERSION_RELEASE_DATE, "2026-01-01");

    final String current = AboutURLConnection.getWelcomeMessage(props, false);
    assertTrue(current.contains("<p>Version: 0.4.0<br/>Published on: 2026-01-01</p>"));
    assertTrue(current.contains("font-size:120% "));
    assertTrue(current.contains("font-size: 90%"));
    assertFalse(current.contains("This version of gngr is old"));
    assertFalse(current.contains("\n"));

    final String old = AboutURLConnection.getWelcomeMessage(props, true);
    assertTrue(old.contains("This version of gngr is old"));
    assertTrue(old.contains("This version (0.4.0, released on 2026-01-01) is more than "
        + PlatformInit.RELEASE_TIMEOUT_DAYS + " days old"));
    assertFalse(old.contains("\n"));
  }

  @Test
  void unknownAboutPathEscapesHtmlAndPreservesPercent() throws IOException {
    final String html = readAbout("foo%20<bar>");
    assertEquals(
        "<p>Unknown about path: foo%20&lt;bar&gt;</p>"
            + "<h3>Known paths are:</h3>"
            + "<ul>"
            + "<li><a href='about:blank'>about:blank</a></li>"
            + "<li><a href='about:bookmarks'>about:bookmarks</a></li>"
            + "<li><a href='about:bookmark-search?term'>about:bookmark-search?term</a></li>"
            + "<li><a href='about:java-properties'>about:java-properties</a></li>"
            + "</ul>",
        html);
  }

  @Test
  void javaPropertiesPageWrapsEscapedPropertiesInPre() throws IOException {
    final String html = readAbout("java-properties");
    assertTrue(html.startsWith("<html>\n<head><title>Java Properties</title></head>\n<body>\n<pre>\n"));
    assertTrue(html.endsWith("</pre>\n</body>\n</html>\n"));
  }
}
