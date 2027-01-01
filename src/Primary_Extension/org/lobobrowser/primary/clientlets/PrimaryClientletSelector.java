/*
    GNU GENERAL PUBLIC LICENSE
    Copyright (C) 2006 The Lobo Project

    This program is free software; you can redistribute it and/or
    modify it under the terms of the GNU General Public
    License as published by the Free Software Foundation; either
    verion 2 of the License, or (at your option) any later version.

    This program is distributed in the hope that it will be useful,
    but WITHOUT ANY WARRANTY; without even the implied warranty of
    MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the GNU
    General Public License for more details.

    You should have received a copy of the GNU General Public
    License along with this library; if not, write to the Free Software
    Foundation, Inc., 51 Franklin St, Fifth Floor, Boston, MA  02110-1301  USA

    Contact info: info@xamjwg.org
 */
/*
 * Created on Sep 18, 2005
 */
package org.lobobrowser.primary.clientlets;

import java.net.URL;
import java.util.Iterator;
import java.util.Locale;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.lobobrowser.clientlet.Clientlet;
import org.lobobrowser.clientlet.ClientletRequest;
import org.lobobrowser.clientlet.ClientletResponse;
import org.lobobrowser.clientlet.ClientletSelector;
import org.lobobrowser.primary.clientlets.download.DownloadClientlet;
import org.lobobrowser.primary.clientlets.html.HtmlClientlet;
import org.lobobrowser.primary.clientlets.img.ImageClientlet;
import org.lobobrowser.ua.RequestType;

public class PrimaryClientletSelector implements ClientletSelector {
  private static final Logger logger = Logger.getLogger(PrimaryClientletSelector.class.getName());

  public PrimaryClientletSelector() {
    super();
  }

  private static String normalizeMimeType(final String mimeType) {
    if (mimeType == null) {
      return null;
    }
    final String trimmed = mimeType.trim();
    return trimmed.isEmpty() ? null : trimmed.toLowerCase(Locale.ROOT);
  }

  private static String extractExtension(final URL url) {
    if (url == null) {
      return "";
    }
    final String path = url.getPath();
    if (path == null) {
      return "";
    }
    final int lastSlashIdx = path.lastIndexOf('/');
    final int lastDotIdx = path.lastIndexOf('.');
    if ((lastDotIdx == -1) || (lastDotIdx <= (lastSlashIdx + 1)) || (lastDotIdx == (path.length() - 1))) {
      return "";
    }
    return path.substring(lastDotIdx + 1).toLowerCase(Locale.ROOT);
  }

  private static String getHeaderIgnoreCase(final ClientletResponse response, final String name) {
    if (response == null) {
      return null;
    }
    String value = response.getHeader(name);
    if (value != null) {
      return value;
    }
    value = response.getHeader(name.toLowerCase(Locale.ROOT));
    if (value != null) {
      return value;
    }
    final Iterator<String> names = response.getHeaderNames();
    if (names != null) {
      while (names.hasNext()) {
        final String headerName = names.next();
        if (name.equalsIgnoreCase(headerName)) {
          return response.getHeader(headerName);
        }
      }
    }
    return null;
  }

  static boolean isAttachmentDisposition(final ClientletResponse response) {
    final String header = getHeaderIgnoreCase(response, "Content-Disposition");
    if (header == null) {
      return false;
    }
    final String trimmed = header.trim();
    final int scIdx = trimmed.indexOf(';');
    final String dispositionType = scIdx == -1 ? trimmed : trimmed.substring(0, scIdx).trim();
    return "attachment".equalsIgnoreCase(dispositionType);
  }

  private static boolean isExplicitDownload(final ClientletRequest request, final ClientletResponse response) {
    return ((request != null) && (request.getRequestType() == RequestType.DOWNLOAD))
        || ((response != null) && (response.getRequestType() == RequestType.DOWNLOAD))
        || isAttachmentDisposition(response);
  }

  public Clientlet select(final ClientletRequest request, final ClientletResponse response) {
    // Don't try to catch too much here.
    // Clientlets here are not overriddable.

    if (isExplicitDownload(request, response)) {
      return new DownloadClientlet();
    }
    final String mimeTypeTL = normalizeMimeType(response.getMimeType());
    if (logger.isLoggable(Level.INFO)) {
      logger.info("select(): mimeType=" + mimeTypeTL);
    }
    if ("text/html".equals(mimeTypeTL) || "image/svg+xml".equals(mimeTypeTL) || "application/xhtml+xml".equals(mimeTypeTL) || "application/xml".equals(mimeTypeTL)) {
      // TODO: XHTML needs its own clientlet.
      return new HtmlClientlet();
    } else if ("image/jpeg".equals(mimeTypeTL) || "image/jpg".equals(mimeTypeTL) || "image/gif".equals(mimeTypeTL)
        || "image/png".equals(mimeTypeTL) || "image/bmp".equals(mimeTypeTL) || "image/x-ms-bmp".equals(mimeTypeTL)) {
      return new ImageClientlet();
    } else if ((mimeTypeTL == null) || "content/unknown".equals(mimeTypeTL)) {
      final String extensionTL = extractExtension(response.getResponseURL());
      if ("html".equals(extensionTL) || "htm".equals(extensionTL) || "xhtml".equals(extensionTL)
          || "xht".equals(extensionTL) || "svg".equals(extensionTL)) {
        return new HtmlClientlet();
      } else if ("gif".equals(extensionTL) || "jpg".equals(extensionTL) || "jpeg".equals(extensionTL)
          || "png".equals(extensionTL) || "bmp".equals(extensionTL)) {
        return new ImageClientlet();
      } else {
        return null;
      }
    } else {
      return null;
    }
  }

  public Clientlet lastResortSelect(final ClientletRequest request, final ClientletResponse response) {
    if (isExplicitDownload(request, response)) {
      return new DownloadClientlet();
    }
    final String mimeTypeTL = normalizeMimeType(response.getMimeType());
    if ((mimeTypeTL != null) && mimeTypeTL.startsWith("text/")) {
      return new TextClientlet();
    } else if ("application/xhtml+xml".equals(mimeTypeTL)) {
      // TODO: XHTML needs its own clientlet.
      return new HtmlClientlet();
    } else if ("application/json".equals(mimeTypeTL)) {
      // TODO: JSON needs its own clientlet.
      return new TextClientlet();
    } else if ((mimeTypeTL == null) || "content/unknown".equals(mimeTypeTL)) {
      final String extensionTL = extractExtension(response.getResponseURL());
      if ("html".equals(extensionTL) || "htm".equals(extensionTL) || "xhtml".equals(extensionTL)
          || "xht".equals(extensionTL) || "svg".equals(extensionTL)) {
        return new HtmlClientlet();
      } else if ("txt".equals(extensionTL) || "xml".equals(extensionTL) || "rss".equals(extensionTL)
          || "xaml".equals(extensionTL)) {
        return new TextClientlet();
      } else if ((mimeTypeTL == null) && extensionTL.isEmpty()) {
        // If mime-type is completely missing on an extensionless URL,
        // assume HTML (e.g. legacy router authentication pages).
        return new HtmlClientlet();
      } else {
        return new DownloadClientlet();
      }
    } else {
      return new DownloadClientlet();
    }
  }
}
