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
package org.lobobrowser.primary.ext;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.MalformedURLException;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

class ComponentSourceHttpsDefaultTest {

  private static final class TestHistory extends BaseHistory<Object> {
    private static final long serialVersionUID = 1L;

    void add(final String url) throws MalformedURLException {
      addAsRecent(new URL(url), Boolean.TRUE);
    }
  }

  @Test
  void potentialMatchesPrioritizeHttpsOverHttp() throws MalformedURLException {
    final TestHistory history = new TestHistory();
    history.add("http://example.com");
    history.add("http://www.example.org");
    history.add("https://example.com");
    history.add("https://www.example.org");

    final List<String> matches = new ArrayList<>(ComponentSource.getPotentialMatches(history, "example", 10));

    assertEquals(List.of(
        "https://example.com",
        "https://www.example.org",
        "http://example.com",
        "http://www.example.org"), matches);
  }

  @Test
  void potentialMatchesDeduplicateAndRespectMax() throws MalformedURLException {
    final TestHistory history = new TestHistory();
    history.add("https://www.example.com");
    history.add("https://web.example.com");
    history.add("http://www.example.com");
    history.add("http://web.example.com");

    final List<String> matchesW = new ArrayList<>(ComponentSource.getPotentialMatches(history, "w", 10));
    assertEquals(List.of(
        "https://web.example.com",
        "https://www.example.com",
        "http://web.example.com",
        "http://www.example.com"), matchesW);

    final List<String> matchesCapped = new ArrayList<>(ComponentSource.getPotentialMatches(history, "ww", 2));
    assertEquals(List.of("https://www.example.com", "http://www.example.com"), matchesCapped);
  }

  @Test
  void potentialMatchesRespectExplicitScheme() throws MalformedURLException {
    final TestHistory history = new TestHistory();
    history.add("http://example.com");
    history.add("https://example.com");

    assertEquals(
        List.of("http://example.com"),
        new ArrayList<>(ComponentSource.getPotentialMatches(history, "http://example", 10)));
    assertEquals(
        List.of("https://example.com"),
        new ArrayList<>(ComponentSource.getPotentialMatches(history, "https://example", 10)));
  }

  @Test
  void potentialMatchesDoNotPrependExtraWww() throws MalformedURLException {
    final TestHistory history = new TestHistory();
    history.add("https://www.example.com");
    history.add("https://www.www.example.com");
    history.add("http://www.example.com");
    history.add("http://www.www.example.com");

    final List<String> matches = new ArrayList<>(ComponentSource.getPotentialMatches(history, "www.example", 10));
    assertEquals(List.of("https://www.example.com", "http://www.example.com"), matches);
  }

  @Test
  void potentialMatchesTreatWindowsDrivePrefixAsFileUrl() throws MalformedURLException {
    final TestHistory history = new TestHistory();
    history.add("file://C:/temp/page.html");
    history.add("https://example.com");

    final List<String> matches = new ArrayList<>(ComponentSource.getPotentialMatches(history, "C:/temp", 10));
    assertEquals(List.of("file://C:/temp/page.html"), matches);
  }

  @Test
  void potentialMatchesReturnEmptyWhenMaxIsNonPositive() throws MalformedURLException {
    final TestHistory history = new TestHistory();
    history.add("https://example.com");

    assertTrue(ComponentSource.getPotentialMatches(history, "example", 0).isEmpty());
    assertTrue(ComponentSource.getPotentialMatches(history, "example", -5).isEmpty());
  }

  @Test
  void recentHostUrlUsesHttps() {
    assertEquals("https://example.com", ComponentSource.recentHostUrl("example.com"));
  }
}
