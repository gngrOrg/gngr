package org.lobobrowser.security;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.FilePermission;
import java.net.URL;
import java.security.CodeSource;
import java.security.PermissionCollection;
import java.security.cert.Certificate;
import java.util.PropertyPermission;

import org.junit.jupiter.api.Test;

class LocalSecurityPolicyTest {

  @Test
  void jsJarGetsMinimalRhinoConfigPermissionsWithoutWildcardAccess() throws Exception {
    final URL jsJarUrl = new File("js.jar").getAbsoluteFile().toURI().toURL();
    final CodeSource cs = new CodeSource(jsJarUrl, (Certificate[]) null);

    final PermissionCollection permissions = LocalSecurityPolicy.getInstance().getPermissions(cs);

    assertTrue(permissions.implies(new PropertyPermission("rhino.debugConfig", "read")));
    assertTrue(permissions.implies(new PropertyPermission("java.vm.name", "read")));
    assertTrue(permissions.implies(new PropertyPermission("line.separator", "read")));
    assertTrue(permissions.implies(new PropertyPermission("rhino.stack.style", "read")));
    assertTrue(permissions.implies(new RuntimePermission("getClassLoader")));

    assertFalse(permissions.implies(new PropertyPermission("*", "read,write")));
    assertFalse(permissions.implies(new RuntimePermission("getenv.*")));
    assertFalse(permissions.implies(new FilePermission("rhino.config", "read")));
    assertFalse(permissions.implies(new FilePermission("rhino-test.config", "read")));
  }

  @Test
  void okHttpJarsMatchVersionAgnosticallyWithMinimalPermissions() throws Exception {
    final URL okHttpUrl = new File("okhttp-jvm-5.6.0.jar").getAbsoluteFile().toURI().toURL();
    final PermissionCollection okHttpPerms = LocalSecurityPolicy.getInstance()
        .getPermissions(new CodeSource(okHttpUrl, (Certificate[]) null));
    assertTrue(okHttpPerms.implies(new PropertyPermission("okhttp.debug", "read")));
    assertTrue(okHttpPerms.implies(new PropertyPermission("java.specification.version", "read")));
    assertTrue(okHttpPerms.implies(new RuntimePermission("modifyThread")));
    assertFalse(okHttpPerms.implies(new PropertyPermission("*", "read,write")));

    final URL okioUrl = new File("okio-jvm-3.19.0.jar").getAbsoluteFile().toURI().toURL();
    final PermissionCollection okioPerms = LocalSecurityPolicy.getInstance()
        .getPermissions(new CodeSource(okioUrl, (Certificate[]) null));
    assertTrue(okioPerms.implies(new RuntimePermission("modifyThread")));
    assertFalse(okioPerms.implies(new PropertyPermission("*", "read,write")));

    final URL kotlinUrl = new File("kotlin-stdlib-2.2.0.jar").getAbsoluteFile().toURI().toURL();
    final PermissionCollection kotlinPerms = LocalSecurityPolicy.getInstance()
        .getPermissions(new CodeSource(kotlinUrl, (Certificate[]) null));
    assertTrue(kotlinPerms.implies(new PropertyPermission("java.specification.version", "read")));
    assertFalse(kotlinPerms.implies(new PropertyPermission("*", "read,write")));
  }
}
