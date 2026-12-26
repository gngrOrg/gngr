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
package org.lobobrowser.primary.settings;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.io.File;
import java.io.IOException;
import java.io.Serializable;
import java.lang.reflect.Constructor;
import java.net.URI;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.PriorityQueue;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.lobobrowser.primary.ext.BookmarkInfo;
import org.lobobrowser.primary.ext.BookmarksHistory;
import org.lobobrowser.primary.ext.NavigationHistory;
import org.lobobrowser.store.StorageManager;

class PrimarySettingsDeserializationTest {

  private final List<String> createdFiles = new ArrayList<>();

  @AfterEach
  void cleanupCreatedSettingsFiles() {
    final File dir = StorageManager.getInstance().getSettingsDirectory();
    for (final String name : this.createdFiles) {
      final File file = new File(dir, name);
      if (file.exists()) {
        file.delete();
      }
    }
    this.createdFiles.clear();
  }

  private void save(final String name, final Serializable data) throws IOException {
    this.createdFiles.add(name);
    StorageManager.getInstance().saveSettings(name, data);
  }

  private static <T> T newInstance(final Class<T> type) throws Exception {
    final Constructor<T> ctor = type.getDeclaredConstructor();
    ctor.setAccessible(true);
    return ctor.newInstance();
  }

  @Test
  void roundTripToolsSettings() throws Exception {
    final ToolsSettings original = newInstance(ToolsSettings.class);
    final SearchEngine customEngine = new SearchEngine("Example", "Example search", "https://example.com/search", "q");
    original.setSearchEngines(new ArrayList<>(List.of(customEngine)));
    original.setSelectedSearchEngine(customEngine);
    original.setDownloadDirectory(new File("/tmp/gngr-downloads"));
    original.setOpenFileDirectory(new File("/tmp/gngr-open"));

    final String name = "test-ToolsSettings";
    save(name, original);

    final ToolsSettings restored = StorageManager.getInstance().retrieveSettings(
        name, ToolsSettings.class.getClassLoader(), ToolsSettings.class);
    assertNotNull(restored);
    assertEquals(1, restored.getSearchEngines().size());
    assertEquals("Example", restored.getSelectedSearchEngine().getName());
    assertEquals(new File("/tmp/gngr-downloads"), restored.getDownloadDirectory());
    assertEquals(new File("/tmp/gngr-open"), restored.getOpenFileDirectory());
  }

  @Test
  void roundTripBookmarksHistory() throws Exception {
    final BookmarksHistory original = newInstance(BookmarksHistory.class);
    final URL pageUrl = URI.create("https://example.com/bookmark").toURL();
    final BookmarkInfo info = new BookmarkInfo();
    info.setUrl(pageUrl);
    info.setTitle("Example Bookmark");
    info.setDescription("Saved page description");
    info.setTags(new String[] { "tag1", "tag2" });
    original.addAsRecent(pageUrl, info);

    final String name = "test-BookmarksHistory";
    save(name, original);

    final BookmarksHistory restored = StorageManager.getInstance().retrieveSettings(
        name, BookmarksHistory.class.getClassLoader(), BookmarksHistory.class);
    assertNotNull(restored);
    final Collection<BookmarkInfo> items = restored.getRecentItemInfo(10);
    assertEquals(1, items.size());
    final BookmarkInfo restoredInfo = items.iterator().next();
    assertEquals(pageUrl, restoredInfo.getUrl());
    assertEquals("Example Bookmark", restoredInfo.getTitle());
    assertEquals("Saved page description", restoredInfo.getDescription());
    assertArrayEquals(new String[] { "tag1", "tag2" }, restoredInfo.getTags());
  }

  @Test
  void roundTripNavigationHistory() throws Exception {
    final NavigationHistory original = newInstance(NavigationHistory.class);
    final URL pageUrl = URI.create("https://example.com/history").toURL();
    original.addAsRecent(pageUrl, null);

    final String name = "test-NavigationHistory";
    save(name, original);

    final NavigationHistory restored = StorageManager.getInstance().retrieveSettings(
        name, NavigationHistory.class.getClassLoader(), NavigationHistory.class);
    assertNotNull(restored);
    final Collection<String> items = restored.getRecentItems(10);
    assertEquals(List.of(pageUrl.toExternalForm()), new ArrayList<>(items));
  }

  @Test
  void rejectsDisallowedGadgetInNavigationHistory() throws Exception {
    final NavigationHistory original = newInstance(NavigationHistory.class);
    final URL evilUrl = URI.create("https://evil.example/").toURL();
    original.addAsRecent(evilUrl, new PriorityQueue<String>());

    final String name = "test-RejectNavigationHistoryGadget";
    save(name, original);

    assertNull(StorageManager.getInstance().retrieveSettings(
        name, NavigationHistory.class.getClassLoader(), NavigationHistory.class));
  }
}
