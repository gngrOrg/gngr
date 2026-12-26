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

    Contact info: lobochief@users.sourceforge.net
 */
/*
 * Created on Jul 10, 2005
 */
package org.lobobrowser.primary.clientlets;

import java.awt.Font;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;

import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;

import org.lobobrowser.clientlet.Clientlet;
import org.lobobrowser.clientlet.ClientletContext;
import org.lobobrowser.clientlet.ClientletException;
import org.lobobrowser.clientlet.ClientletResponse;
import org.lobobrowser.clientlet.SimpleComponentContent;
import org.lobobrowser.html.js.Window;
import org.lobobrowser.html.style.HtmlValues;
import org.lobobrowser.primary.clientlets.html.HtmlRendererContextImpl;
import org.lobobrowser.settings.AppearanceSettings;
import org.lobobrowser.util.Urls;
import org.lobobrowser.util.io.IORoutines;

public final class TextClientlet implements Clientlet {
  private static final Set<JTextArea> ACTIVE_TEXT_AREAS = Collections.synchronizedSet(
      Collections.newSetFromMap(new WeakHashMap<>()));

  public TextClientlet() {
  }

  private static void applyContentFont(final JTextArea textArea, final float scale, final int minFontSize) {
    final int size = Math.round(HtmlValues.clampFontSize(HtmlValues.DEFAULT_FONT_SIZE * scale, minFontSize));
    textArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, size));
  }

  public static void refreshAllTextViewsForFontScale() {
    final List<JTextArea> textAreas;
    synchronized (ACTIVE_TEXT_AREAS) {
      textAreas = new ArrayList<>(ACTIVE_TEXT_AREAS);
    }
    final AppearanceSettings settings = AppearanceSettings.getInstance();
    final float scale = settings.getContentFontScale();
    final int minFontSize = settings.getMinContentFontSize();
    final Runnable task = () -> {
      for (final JTextArea textArea : textAreas) {
        applyContentFont(textArea, scale, minFontSize);
        textArea.revalidate();
        textArea.repaint();
      }
    };
    if (SwingUtilities.isEventDispatchThread()) {
      task.run();
    } else {
      SwingUtilities.invokeLater(task);
    }
  }

  private static String resolveCharset(final String charset) {
    if ((charset != null) && !charset.isBlank()) {
      try {
        if (Charset.isSupported(charset)) {
          return charset;
        }
      } catch (final IllegalArgumentException ignored) {
        // Fall back to UTF-8 below.
      }
    }
    return StandardCharsets.UTF_8.name();
  }

  public void process(final ClientletContext context) throws ClientletException {
    System.out.println("Processing text client");
    final ClientletResponse response = context.getResponse();
    try (
      final InputStream in = response.getInputStream()) {
      final String text = IORoutines.loadAsText(in, resolveCharset(response.getCharset()));
      final String mimeType = response.getMimeType();
      final URL responseURL = response.getResponseURL();
      final String title = responseURL == null ? null : Urls.getNoRefForm(responseURL);
      final JTextArea textArea = new JTextArea(text);
      textArea.setEditable(false);
      final AppearanceSettings settings = AppearanceSettings.getInstance();
      applyContentFont(textArea, settings.getContentFontScale(), settings.getMinContentFontSize());
      ACTIVE_TEXT_AREAS.add(textArea);
      final JScrollPane pane = new JScrollPane(textArea);
      final HtmlRendererContextImpl rcontext = HtmlRendererContextImpl.getHtmlRendererContext(context.getNavigatorFrame());
      rcontext.getHtmlPanel().setDocument(new SimpleDocument(mimeType), rcontext);
      context.setResultingContent(new SimpleComponentContent(pane, title, text) {
        @Override
        public String getMimeType() {
          return mimeType;
        }

        @Override
        public void navigatedNotify() {
          System.out.println("Navigated");
          rcontext.jobsFinished();
          Window.getWindow(rcontext).jobsFinished();
        }
      });
    } catch (final IOException ioe) {
      throw new ClientletException(ioe);
    }
  }
}
