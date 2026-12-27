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
package org.lobobrowser.store;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Rectangle;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InvalidClassException;
import java.io.ObjectOutputStream;
import java.io.Serializable;
import java.io.SerializablePermission;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Proxy.Type;
import java.security.CodeSource;
import java.security.PermissionCollection;
import java.security.cert.Certificate;
import java.util.ArrayList;
import java.util.List;
import java.util.PriorityQueue;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.lobobrowser.security.LocalSecurityPolicy;
import org.lobobrowser.settings.AppearanceSettings;
import org.lobobrowser.settings.AssociatedSettings;
import org.lobobrowser.settings.BooleanSettings;
import org.lobobrowser.settings.CacheSettings;
import org.lobobrowser.settings.ConnectionSettings;
import org.lobobrowser.settings.GeneralSettings;
import org.lobobrowser.settings.UserAgentMode;
import org.lobobrowser.util.LRUCache;

class StorageManagerSettingsFilterTest {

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

  private static byte[] serialize(final Object obj) throws IOException {
    final ByteArrayOutputStream baos = new ByteArrayOutputStream();
    try (ObjectOutputStream oos = new ObjectOutputStream(baos)) {
      oos.writeObject(obj);
    }
    return baos.toByteArray();
  }

  private static void injectIntoAssociatedCache(final AssociatedSettings settings, final Object value)
      throws Exception {
    final Field cacheField = AssociatedSettings.class.getDeclaredField("userNameByHost");
    cacheField.setAccessible(true);
    final LRUCache cache = (LRUCache) cacheField.get(settings);
    cache.put("example.com", value, 1);
  }

  private static final class SerializableHandler implements InvocationHandler, Serializable {
    private static final long serialVersionUID = 1L;

    @Override
    public Object invoke(final Object proxy, final Method method, final Object[] args) {
      return null;
    }
  }

  @Test
  void roundTripAppearanceSettings() throws Exception {
    final AppearanceSettings original = newInstance(AppearanceSettings.class);
    original.setContentFontScale(1.40f);
    original.setUiFontScale(1.15f);
    original.setMinContentFontSize(12);

    final String name = "test-AppearanceSettings";
    save(name, original);

    final AppearanceSettings restored = StorageManager.getInstance().retrieveSettings(
        name, AppearanceSettings.class.getClassLoader(), AppearanceSettings.class);
    assertNotNull(restored);
    assertEquals(1.40f, restored.getContentFontScale(), 0.0001f);
    assertEquals(1.15f, restored.getUiFontScale(), 0.0001f);
    assertEquals(12, restored.getMinContentFontSize());
  }

  @Test
  void roundTripAssociatedSettings() throws Exception {
    final AssociatedSettings original = newInstance(AssociatedSettings.class);
    original.setUserNameForHost("example.com", "alice");

    final String name = "test-AssociatedSettings";
    save(name, original);

    final AssociatedSettings restored = StorageManager.getInstance().retrieveSettings(
        name, AssociatedSettings.class.getClassLoader(), AssociatedSettings.class);
    assertNotNull(restored);
    assertEquals("alice", restored.getUserNameForHost("example.com"));
  }

  @Test
  void roundTripBooleanSettingsAndSingleArgOverload() throws Exception {
    final BooleanSettings original = newInstance(BooleanSettings.class);
    original.setHttpUseChunkedEncodingPOST(true);

    final String name = BooleanSettings.class.getSimpleName();
    save(name, original);

    final BooleanSettings restored = StorageManager.getInstance().retrieveSettings(BooleanSettings.class);
    assertNotNull(restored);
    assertTrue(restored.isHttpUseChunkedEncodingPOST());
  }

  @Test
  void roundTripCacheSettings() throws Exception {
    final CacheSettings original = newInstance(CacheSettings.class);
    original.setDefaultCacheExpirationOffset(123);

    final String name = "test-CacheSettings";
    save(name, original);

    final CacheSettings restored = StorageManager.getInstance().retrieveSettings(
        name, CacheSettings.class.getClassLoader(), CacheSettings.class);
    assertNotNull(restored);
    assertEquals(123, restored.getDefaultCacheExpirationOffset());
  }

  @Test
  void roundTripConnectionSettingsAllAddressForms() throws Exception {
    final InetSocketAddress[] addresses = new InetSocketAddress[] {
        InetSocketAddress.createUnresolved("proxy.local", 1080),
        new InetSocketAddress(InetAddress.getByName("127.0.0.1"), 8080),
        new InetSocketAddress(InetAddress.getByName("::1"), 8080),
        new InetSocketAddress(
            Inet6Address.getByAddress("fe80::1", InetAddress.getByName("fe80::1").getAddress(), 1),
            8080)
    };
    final Type[] proxyTypes = new Type[] { Type.SOCKS, Type.HTTP, Type.HTTP, Type.SOCKS };

    for (int i = 0; i < addresses.length; i++) {
      final ConnectionSettings original = newInstance(ConnectionSettings.class);
      original.setProxyType(proxyTypes[i]);
      original.setInetSocketAddress(addresses[i]);
      original.setAuthenticated(true);
      original.setUserName("user-" + i);
      original.setPassword("pass-" + i);

      final String name = "test-ConnectionSettings-" + i;
      save(name, original);

      final ConnectionSettings restored = StorageManager.getInstance().retrieveSettings(
          name, ConnectionSettings.class.getClassLoader(), ConnectionSettings.class);
      assertNotNull(restored);
      assertEquals(proxyTypes[i], restored.getProxyType());
      assertEquals(addresses[i].getPort(), restored.getInetSocketAddress().getPort());
      assertEquals("user-" + i, restored.getUserName());
      assertEquals("pass-" + i, restored.getPassword());
    }
  }

  @Test
  void roundTripGeneralSettingsDefaultAndCustomStartupUrls() throws Exception {
    final GeneralSettings defaultList = newInstance(GeneralSettings.class);
    defaultList.setInitialWindowBounds(new Rectangle(10, 20, 800, 600));
    final String defaultName = "test-GeneralSettings-default";
    save(defaultName, defaultList);

    final GeneralSettings restoredDefault = StorageManager.getInstance().retrieveSettings(
        defaultName, GeneralSettings.class.getClassLoader(), GeneralSettings.class);
    assertNotNull(restoredDefault);
    assertEquals(new Rectangle(10, 20, 800, 600), restoredDefault.getInitialWindowBounds());
    assertEquals(1, restoredDefault.getStartupURLs().length);

    final GeneralSettings customList = newInstance(GeneralSettings.class);
    customList.setStartupURLs(new String[] { "https://example.com", "https://example.org" });
    customList.setInitialWindowBounds(new Rectangle(0, 0, 1024, 768));
    final String customName = "test-GeneralSettings-custom";
    save(customName, customList);

    final GeneralSettings restoredCustom = StorageManager.getInstance().retrieveSettings(
        customName, GeneralSettings.class.getClassLoader(), GeneralSettings.class);
    assertNotNull(restoredCustom);
    assertArrayEquals(
        new String[] { "https://example.com", "https://example.org" },
        restoredCustom.getStartupURLs());
    assertEquals(new Rectangle(0, 0, 1024, 768), restoredCustom.getInitialWindowBounds());
  }

  @Test
  void roundTripGeneralSettingsUserAgentModesAndLegacyNullFields() throws Exception {
    for (final UserAgentMode mode : UserAgentMode.values()) {
      final GeneralSettings original = newInstance(GeneralSettings.class);
      original.setUserAgentMode(mode);
      original.setCustomUserAgent("CustomAgent/" + mode.name());
      final String name = "test-GeneralSettings-ua-" + mode.name();
      save(name, original);

      final GeneralSettings restored = StorageManager.getInstance().retrieveSettings(
          name, GeneralSettings.class.getClassLoader(), GeneralSettings.class);
      assertNotNull(restored);
      assertEquals(mode, restored.getUserAgentMode());
      assertEquals("CustomAgent/" + mode.name(), restored.getCustomUserAgent());
    }

    final GeneralSettings legacy = newInstance(GeneralSettings.class);
    final Field modeField = GeneralSettings.class.getDeclaredField("userAgentMode");
    modeField.setAccessible(true);
    modeField.set(legacy, null);
    final Field customField = GeneralSettings.class.getDeclaredField("customUserAgent");
    customField.setAccessible(true);
    customField.set(legacy, null);
    final String legacyName = "test-GeneralSettings-ua-legacy-null";
    save(legacyName, legacy);

    final GeneralSettings restoredLegacy = StorageManager.getInstance().retrieveSettings(
        legacyName, GeneralSettings.class.getClassLoader(), GeneralSettings.class);
    assertNotNull(restoredLegacy);
    assertEquals(UserAgentMode.EMPTY, restoredLegacy.getUserAgentMode());
    assertEquals("", restoredLegacy.getCustomUserAgent());
  }

  @Test
  @SuppressWarnings("unchecked")
  void roundTripPackagePrivateSettingsClasses() throws Exception {
    final String[] classNames = new String[] {
        "org.lobobrowser.settings.CookieSettings",
        "org.lobobrowser.settings.ManagedStoreSettings"
    };
    for (final String className : classNames) {
      final Class<? extends Serializable> cls = (Class<? extends Serializable>) Class.forName(className);
      final Serializable instance = newInstance(cls);
      final String name = "test-" + cls.getSimpleName();
      save(name, instance);

      final Serializable restored = StorageManager.getInstance().retrieveSettings(
          name, cls.getClassLoader(), cls);
      assertNotNull(restored);
      assertEquals(cls, restored.getClass());
    }
  }

  @Test
  void rejectsDisallowedRootClass() throws Exception {
    final PriorityQueue<String> queue = new PriorityQueue<>();
    queue.add("payload");
    final byte[] bytes = serialize(queue);

    try (ClassLoaderObjectInputStream ois = new ClassLoaderObjectInputStream(
        new ByteArrayInputStream(bytes),
        StorageManager.class.getClassLoader(),
        Serializable.class,
        StorageManager.SETTINGS_INPUT_FILTER)) {
      assertThrows(InvalidClassException.class, ois::readObject);
    }

    final String name = "test-RejectRoot";
    save(name, queue);
    assertNull(StorageManager.getInstance().retrieveSettings(
        name, StorageManager.class.getClassLoader(), Serializable.class));
  }

  @Test
  void rejectsDisallowedGadgetInsideAssociatedSettings() throws Exception {
    final AssociatedSettings settings = newInstance(AssociatedSettings.class);
    final PriorityQueue<String> gadget = new PriorityQueue<>();
    gadget.add("evil");
    injectIntoAssociatedCache(settings, gadget);

    final byte[] bytes = serialize(settings);
    try (ClassLoaderObjectInputStream ois = new ClassLoaderObjectInputStream(
        new ByteArrayInputStream(bytes),
        AssociatedSettings.class.getClassLoader(),
        AssociatedSettings.class,
        StorageManager.SETTINGS_INPUT_FILTER)) {
      assertThrows(InvalidClassException.class, ois::readObject);
    }

    final String name = "test-RejectGadget";
    save(name, settings);
    assertNull(StorageManager.getInstance().retrieveSettings(
        name, AssociatedSettings.class.getClassLoader(), AssociatedSettings.class));
  }

  @Test
  void rejectsDynamicProxyInsideAssociatedSettings() throws Exception {
    final AssociatedSettings settings = newInstance(AssociatedSettings.class);
    final Object proxy = Proxy.newProxyInstance(
        Runnable.class.getClassLoader(),
        new Class<?>[] { Runnable.class, Serializable.class },
        new SerializableHandler());
    injectIntoAssociatedCache(settings, proxy);

    final byte[] bytes = serialize(settings);
    try (ClassLoaderObjectInputStream ois = new ClassLoaderObjectInputStream(
        new ByteArrayInputStream(bytes),
        AssociatedSettings.class.getClassLoader(),
        AssociatedSettings.class,
        StorageManager.SETTINGS_INPUT_FILTER)) {
      assertThrows(InvalidClassException.class, ois::readObject);
    }

    final String name = "test-RejectProxy";
    save(name, settings);
    assertNull(StorageManager.getInstance().retrieveSettings(
        name, AssociatedSettings.class.getClassLoader(), AssociatedSettings.class));
  }

  @Test
  void rejectsDeeplyNestedListExceedingSettingsMaxDepth() throws Exception {
    final AssociatedSettings settings = newInstance(AssociatedSettings.class);
    ArrayList<Object> deep = new ArrayList<>();
    deep.add("leaf");
    for (int i = 0; i < 20; i++) {
      final ArrayList<Object> wrapper = new ArrayList<>();
      wrapper.add(deep);
      deep = wrapper;
    }
    injectIntoAssociatedCache(settings, deep);

    final byte[] bytes = serialize(settings);
    try (ClassLoaderObjectInputStream ois = new ClassLoaderObjectInputStream(
        new ByteArrayInputStream(bytes),
        AssociatedSettings.class.getClassLoader(),
        AssociatedSettings.class,
        StorageManager.SETTINGS_INPUT_FILTER)) {
      assertThrows(InvalidClassException.class, ois::readObject);
    }

    final String name = "test-RejectDepth";
    save(name, settings);
    assertNull(StorageManager.getInstance().retrieveSettings(
        name, AssociatedSettings.class.getClassLoader(), AssociatedSettings.class));
  }

  @Test
  void rejectsOversizedStringArrayInGeneralSettings() throws Exception {
    final GeneralSettings settings = newInstance(GeneralSettings.class);
    settings.setStartupURLs(new String[(int) StorageManager.SETTINGS_MAX_ARRAY_LENGTH + 1]);

    final byte[] bytes = serialize(settings);
    try (ClassLoaderObjectInputStream ois = new ClassLoaderObjectInputStream(
        new ByteArrayInputStream(bytes),
        GeneralSettings.class.getClassLoader(),
        GeneralSettings.class,
        StorageManager.SETTINGS_INPUT_FILTER)) {
      assertThrows(InvalidClassException.class, ois::readObject);
    }

    final String name = "test-RejectStringArray";
    save(name, settings);
    assertNull(StorageManager.getInstance().retrieveSettings(
        name, GeneralSettings.class.getClassLoader(), GeneralSettings.class));
  }

  @Test
  void rejectsOversizedByteArrayInAssociatedSettings() throws Exception {
    final AssociatedSettings settings = newInstance(AssociatedSettings.class);
    injectIntoAssociatedCache(settings, new byte[(int) StorageManager.SETTINGS_MAX_ARRAY_LENGTH + 1]);

    final byte[] bytes = serialize(settings);
    try (ClassLoaderObjectInputStream ois = new ClassLoaderObjectInputStream(
        new ByteArrayInputStream(bytes),
        AssociatedSettings.class.getClassLoader(),
        AssociatedSettings.class,
        StorageManager.SETTINGS_INPUT_FILTER)) {
      assertThrows(InvalidClassException.class, ois::readObject);
    }

    final String name = "test-RejectByteArray";
    save(name, settings);
    assertNull(StorageManager.getInstance().retrieveSettings(
        name, AssociatedSettings.class.getClassLoader(), AssociatedSettings.class));
  }

  @Test
  void localSecurityPolicyGrantsSerialFilterPermissionToCoreJar() throws Exception {
    final CodeSource coreJarSource = new CodeSource(new File("core.jar").toURI().toURL(), (Certificate[]) null);
    final PermissionCollection perms = LocalSecurityPolicy.getInstance().getPermissions(coreJarSource);
    assertTrue(perms.implies(new SerializablePermission("serialFilter")));
  }
}
