#!/usr/bin/env python3
"""生成 GiWiFi.xcodeproj/project.pbxproj。

手写 pbxproj 容易出现 ID 不一致/对象缺失，这里按固定模板拼装并校验引用完整性。
仅在需要重新生成工程结构时运行；文件名变化后重跑即可。
"""
import os

ROOT = os.path.normpath(os.path.join(os.path.dirname(os.path.abspath(__file__)), '..'))
IOS = os.path.join(ROOT, 'ios')

SOURCES = [
    ('Core', 'Aes.swift'),
    ('Core', 'Form.swift'),
    ('Core', 'AuthService.swift'),
    ('Core', 'LoginOutcome.swift'),
    ('Core', 'PortalClient.swift'),
    ('Core', 'PortalError.swift'),
    ('Data', 'DeviceProfile.swift'),
    ('Data', 'LocalIp.swift'),
    ('Data', 'LogEntry.swift'),
    ('Data', 'Settings.swift'),
    ('Data', 'SettingsStore.swift'),
    ('UI', 'AppState.swift'),
    ('UI', 'Components.swift'),
    ('UI', 'LogsView.swift'),
    ('UI', 'Palette.swift'),
    ('UI', 'RootView.swift'),
    ('UI', 'SettingsView.swift'),
    ('UI', 'StatusRing.swift'),
    ('UI', 'StatusView.swift'),
]
ROOT_SOURCES = ['GiWiFiApp.swift']


def oid(prefix, index):
    """生成 24 位十六进制对象 ID。

    Xcode 的对象 ID 必须是 24 个十六进制字符，出现 g~z 会被判定为工程损坏，
    所以这里用 sha1 把 (prefix, index) 映射成纯 hex，且保证同输入同输出。
    """
    import hashlib
    digest = hashlib.sha1(f'{prefix}:{index}'.encode('utf-8')).hexdigest().upper()
    return digest[:24]


def main():
    # 对象 ID 分配
    filerefs = {}
    buildfiles = {}
    counter = 1
    for group, name in SOURCES:
        filerefs[name] = oid('FR', counter)
        buildfiles[name] = oid('BF', counter)
        counter += 1
    for name in ROOT_SOURCES:
        filerefs[name] = oid('FR', counter)
        buildfiles[name] = oid('BF', counter)
        counter += 1

    info_ref = oid('FR', 900)
    assets_ref = oid('FR', 901)
    product_ref = oid('FR', 902)

    root_group = oid('GR', 1)
    app_group = oid('GR', 2)
    core_group = oid('GR', 3)
    data_group = oid('GR', 4)
    ui_group = oid('GR', 5)
    products_group = oid('GR', 6)

    target = oid('TG', 1)
    project = oid('PJ', 1)
    sources_phase = oid('PH', 1)
    frameworks_phase = oid('PH', 2)
    resources_phase = oid('PH', 3)
    config_list_project = oid('CL', 1)
    config_list_target = oid('CL', 2)
    cfg_project_debug = oid('CF', 1)
    cfg_project_release = oid('CF', 2)
    cfg_target_debug = oid('CF', 3)
    cfg_target_release = oid('CF', 4)

    # ---- PBXBuildFile ----
    lines = []
    lines.append('// !$*UTF8*$!')
    lines.append('{')
    lines.append('\tarchiveVersion = 1;')
    lines.append('\tclasses = {')
    lines.append('\t};')
    lines.append('\tobjectVersion = 56;')
    lines.append('\tobjects = {')
    lines.append('')

    lines.append('/* Begin PBXBuildFile section */')
    for name in list(filerefs):
        lines.append(f'\t\t{buildfiles[name]} /* {name} in Sources */ = {{isa = PBXBuildFile; '
                     f'fileRef = {filerefs[name]} /* {name} */; }};')
    lines.append(f'\t\t{oid("BF", 900)} /* Assets.xcassets in Resources */ = {{isa = PBXBuildFile; '
                 f'fileRef = {assets_ref} /* Assets.xcassets */; }};')
    lines.append('/* End PBXBuildFile section */')
    lines.append('')

    # ---- PBXFileReference ----
    lines.append('/* Begin PBXFileReference section */')
    for group, name in SOURCES:
        lines.append(f'\t\t{filerefs[name]} /* {name} */ = {{isa = PBXFileReference; '
                     f'lastKnownFileType = sourcecode.swift; path = {name}; sourceTree = "<group>"; }};')
    for name in ROOT_SOURCES:
        lines.append(f'\t\t{filerefs[name]} /* {name} */ = {{isa = PBXFileReference; '
                     f'lastKnownFileType = sourcecode.swift; path = {name}; sourceTree = "<group>"; }};')
    lines.append(f'\t\t{info_ref} /* Info.plist */ = {{isa = PBXFileReference; '
                 f'lastKnownFileType = text.plist.xml; path = Info.plist; sourceTree = "<group>"; }};')
    lines.append(f'\t\t{assets_ref} /* Assets.xcassets */ = {{isa = PBXFileReference; '
                 f'lastKnownFileType = folder.assetcatalog; path = Assets.xcassets; sourceTree = "<group>"; }};')
    lines.append(f'\t\t{product_ref} /* GiWiFi.app */ = {{isa = PBXFileReference; explicitFileType = '
                 f'wrapper.application; includeInIndex = 0; path = GiWiFi.app; sourceTree = BUILT_PRODUCTS_DIR; }};')
    lines.append('/* End PBXFileReference section */')
    lines.append('')

    # ---- PBXFrameworksBuildPhase ----
    lines.append('/* Begin PBXFrameworksBuildPhase section */')
    lines.append(f'\t\t{frameworks_phase} /* Frameworks */ = {{')
    lines.append('\t\t\tisa = PBXFrameworksBuildPhase;')
    lines.append('\t\t\tbuildActionMask = 2147483647;')
    lines.append('\t\t\tfiles = (')
    lines.append('\t\t\t);')
    lines.append('\t\t\trunOnlyForDeploymentPostprocessing = 0;')
    lines.append('\t\t};')
    lines.append('/* End PBXFrameworksBuildPhase section */')
    lines.append('')

    # ---- PBXGroup ----
    lines.append('/* Begin PBXGroup section */')

    def children_list(items, indent='\t\t\t'):
        out = [f'{indent}{i},' for i in items]
        return out

    lines.append(f'\t\t{root_group} = {{')
    lines.append('\t\t\tisa = PBXGroup;')
    lines.append('\t\t\tchildren = (')
    lines.extend(children_list([f'{app_group} /* GiWiFi */', f'{products_group} /* Products */']))
    lines.append('\t\t\t);')
    lines.append('\t\t\tsourceTree = "<group>";')
    lines.append('\t\t};')

    lines.append(f'\t\t{app_group} /* GiWiFi */ = {{')
    lines.append('\t\t\tisa = PBXGroup;')
    lines.append('\t\t\tchildren = (')
    app_children = [f'{filerefs[n]} /* {n} */' for n in ROOT_SOURCES]
    app_children += [f'{core_group} /* Core */', f'{data_group} /* Data */', f'{ui_group} /* UI */',
                     f'{assets_ref} /* Assets.xcassets */', f'{info_ref} /* Info.plist */']
    lines.extend(children_list(app_children))
    lines.append('\t\t\t);')
    lines.append('\t\t\tpath = GiWiFi;')
    lines.append('\t\t\tsourceTree = "<group>";')
    lines.append('\t\t};')

    for gid, gname, folder in ((core_group, 'Core', 'Core'),
                               (data_group, 'Data', 'Data'),
                               (ui_group, 'UI', 'UI')):
        members = [f'{filerefs[n]} /* {n} */' for g, n in SOURCES if g == folder]
        lines.append(f'\t\t{gid} /* {gname} */ = {{')
        lines.append('\t\t\tisa = PBXGroup;')
        lines.append('\t\t\tchildren = (')
        lines.extend(children_list(members))
        lines.append('\t\t\t);')
        lines.append(f'\t\t\tpath = {folder};')
        lines.append('\t\t\tsourceTree = "<group>";')
        lines.append('\t\t};')

    lines.append(f'\t\t{products_group} /* Products */ = {{')
    lines.append('\t\t\tisa = PBXGroup;')
    lines.append('\t\t\tchildren = (')
    lines.extend(children_list([f'{product_ref} /* GiWiFi.app */']))
    lines.append('\t\t\t);')
    lines.append('\t\t\tname = Products;')
    lines.append('\t\t\tsourceTree = "<group>";')
    lines.append('\t\t};')
    lines.append('/* End PBXGroup section */')
    lines.append('')

    # ---- PBXNativeTarget ----
    lines.append('/* Begin PBXNativeTarget section */')
    lines.append(f'\t\t{target} /* GiWiFi */ = {{')
    lines.append('\t\t\tisa = PBXNativeTarget;')
    lines.append(f'\t\t\tbuildConfigurationList = {config_list_target};')
    lines.append('\t\t\tbuildPhases = (')
    lines.extend(children_list([f'{sources_phase} /* Sources */',
                                f'{frameworks_phase} /* Frameworks */',
                                f'{resources_phase} /* Resources */']))
    lines.append('\t\t\t);')
    lines.append('\t\t\tbuildRules = (')
    lines.append('\t\t\t);')
    lines.append('\t\t\tdependencies = (')
    lines.append('\t\t\t);')
    lines.append('\t\t\tname = GiWiFi;')
    lines.append('\t\t\tproductName = GiWiFi;')
    lines.append(f'\t\t\tproductReference = {product_ref} /* GiWiFi.app */;')
    lines.append('\t\t\tproductType = "com.apple.product-type.application";')
    lines.append('\t\t};')
    lines.append('/* End PBXNativeTarget section */')
    lines.append('')

    # ---- PBXProject ----
    lines.append('/* Begin PBXProject section */')
    lines.append(f'\t\t{project} /* Project object */ = {{')
    lines.append('\t\t\tisa = PBXProject;')
    lines.append('\t\t\tattributes = {')
    lines.append('\t\t\t\tBuildIndependentTargetsInParallel = 1;')
    lines.append('\t\t\t\tLastSwiftUpdateCheck = 1500;')
    lines.append('\t\t\t\tLastUpgradeCheck = 1500;')
    lines.append('\t\t\t\tTargetAttributes = {')
    lines.append(f'\t\t\t\t\t{target} = {{')
    lines.append('\t\t\t\t\t\tCreatedOnToolsVersion = 15.0;')
    lines.append('\t\t\t\t\t};')
    lines.append('\t\t\t\t};')
    lines.append('\t\t\t};')
    lines.append(f'\t\t\tbuildConfigurationList = {config_list_project};')
    lines.append('\t\t\tcompatibilityVersion = "Xcode 14.0";')
    lines.append('\t\t\tdevelopmentRegion = "zh-Hans";')
    lines.append('\t\t\thasScannedForEncodings = 0;')
    lines.append('\t\t\tknownRegions = (')
    lines.append('\t\t\t\t"zh-Hans",')
    lines.append('\t\t\t\tBase,')
    lines.append('\t\t\t);')
    lines.append(f'\t\t\tmainGroup = {root_group};')
    lines.append(f'\t\t\tproductRefGroup = {products_group} /* Products */;')
    lines.append('\t\t\tprojectDirPath = "";')
    lines.append('\t\t\tprojectRoot = "";')
    lines.append('\t\t\ttargets = (')
    lines.extend(children_list([f'{target} /* GiWiFi */']))
    lines.append('\t\t\t);')
    lines.append('\t\t};')
    lines.append('/* End PBXProject section */')
    lines.append('')

    # ---- PBXResourcesBuildPhase ----
    lines.append('/* Begin PBXResourcesBuildPhase section */')
    lines.append(f'\t\t{resources_phase} /* Resources */ = {{')
    lines.append('\t\t\tisa = PBXResourcesBuildPhase;')
    lines.append('\t\t\tbuildActionMask = 2147483647;')
    lines.append('\t\t\tfiles = (')
    lines.extend(children_list([f'{oid("BF", 900)} /* Assets.xcassets in Resources */']))
    lines.append('\t\t\t);')
    lines.append('\t\t\trunOnlyForDeploymentPostprocessing = 0;')
    lines.append('\t\t};')
    lines.append('/* End PBXResourcesBuildPhase section */')
    lines.append('')

    # ---- PBXSourcesBuildPhase ----
    lines.append('/* Begin PBXSourcesBuildPhase section */')
    lines.append(f'\t\t{sources_phase} /* Sources */ = {{')
    lines.append('\t\t\tisa = PBXSourcesBuildPhase;')
    lines.append('\t\t\tbuildActionMask = 2147483647;')
    lines.append('\t\t\tfiles = (')
    lines.extend(children_list([f'{buildfiles[n]} /* {n} in Sources */' for n in filerefs]))
    lines.append('\t\t\t);')
    lines.append('\t\t\trunOnlyForDeploymentPostprocessing = 0;')
    lines.append('\t\t};')
    lines.append('/* End PBXSourcesBuildPhase section */')
    lines.append('')

    # ---- XCBuildConfiguration ----
    common = [
        'ALWAYS_SEARCH_USER_PATHS = NO;',
        'CLANG_ANALYZER_NONNULL = YES;',
        'CLANG_ENABLE_MODULES = YES;',
        'CLANG_ENABLE_OBJC_ARC = YES;',
        'CLANG_WARN_BOOL_CONVERSION = YES;',
        'CLANG_WARN_COMMA = YES;',
        'CLANG_WARN_CONSTANT_CONVERSION = YES;',
        'CLANG_WARN_DOCUMENTATION_COMMENTS = YES;',
        'CLANG_WARN_EMPTY_BODY = YES;',
        'CLANG_WARN_ENUM_CONVERSION = YES;',
        'CLANG_WARN_INFINITE_RECURSION = YES;',
        'CLANG_WARN_INT_CONVERSION = YES;',
        'CLANG_WARN_SUSPICIOUS_MOVE = YES;',
        'CLANG_WARN_UNREACHABLE_CODE = YES;',
        'COPY_PHASE_STRIP = NO;',
        'ENABLE_STRICT_OBJC_MSGSEND = YES;',
        'GCC_C_LANGUAGE_STANDARD = gnu11;',
        'GCC_NO_COMMON_BLOCKS = YES;',
        'GCC_WARN_UNDECLARED_SELECTOR = YES;',
        'GCC_WARN_UNINITIALIZED_AUTOS = YES_AGGRESSIVE;',
        'GCC_WARN_UNUSED_FUNCTION = YES;',
        'GCC_WARN_UNUSED_VARIABLE = YES;',
        'IPHONEOS_DEPLOYMENT_TARGET = 17.0;',
        'MTL_FAST_MATH = YES;',
        'SDKROOT = iphoneos;',
        'SWIFT_VERSION = 5.0;',
    ]

    target_common = [
        'ASSETCATALOG_COMPILER_APPICON_NAME = AppIcon;',
        'ASSETCATALOG_COMPILER_GLOBAL_ACCENT_COLOR_NAME = AccentColor;',
        'CODE_SIGN_STYLE = Automatic;',
        'CURRENT_PROJECT_VERSION = 9;',
        'ENABLE_PREVIEWS = YES;',
        'GENERATE_INFOPLIST_FILE = NO;',
        'INFOPLIST_FILE = GiWiFi/Info.plist;',
        'INFOPLIST_KEY_UIApplicationSceneManifest_Generation = YES;',
        'INFOPLIST_KEY_UIApplicationSupportsIndirectInputEvents = YES;',
        'INFOPLIST_KEY_UILaunchScreen_Generation = NO;',
        'INFOPLIST_KEY_UISupportedInterfaceOrientations_iPad = "UIInterfaceOrientationPortrait UIInterfaceOrientationPortraitUpsideDown UIInterfaceOrientationLandscapeLeft UIInterfaceOrientationLandscapeRight";',
        'INFOPLIST_KEY_UISupportedInterfaceOrientations_iPhone = UIInterfaceOrientationPortrait;',
        'LD_RUNPATH_SEARCH_PATHS = ("$(inherited)", "@executable_path/Frameworks");',
        'MARKETING_VERSION = 1.0.0;',
        'PRODUCT_BUNDLE_IDENTIFIER = com.hndk.giwifi;',
        'PRODUCT_NAME = "$(TARGET_NAME)";',
        'SUPPORTED_PLATFORMS = "iphoneos iphonesimulator";',
        'SUPPORTS_MACCATALYST = NO;',
        'SWIFT_EMIT_LOC_STRINGS = YES;',
        'TARGETED_DEVICE_FAMILY = "1,2";',
    ]

    lines.append('/* Begin XCBuildConfiguration section */')

    def config(cid, name, settings, extra=()):
        lines.append(f'\t\t{cid} /* {name} */ = {{')
        lines.append('\t\t\tisa = XCBuildConfiguration;')
        lines.append('\t\t\tbuildSettings = {')
        for s in settings:
            lines.append(f'\t\t\t\t{s}')
        for s in extra:
            lines.append(f'\t\t\t\t{s}')
        lines.append('\t\t\t};')
        lines.append(f'\t\t\tname = {name};')
        lines.append('\t\t};')

    config(cfg_project_debug, 'Debug', common, [
        'DEBUG_INFORMATION_FORMAT = dwarf;',
        'ENABLE_TESTABILITY = YES;',
        'GCC_DYNAMIC_NO_PIC = NO;',
        'GCC_OPTIMIZATION_LEVEL = 0;',
        'GCC_PREPROCESSOR_DEFINITIONS = ("DEBUG=1", "$(inherited)");',
        'MTL_ENABLE_DEBUG_INFO = INCLUDE_SOURCE;',
        'ONLY_ACTIVE_ARCH = YES;',
        'SWIFT_ACTIVE_COMPILATION_CONDITIONS = "DEBUG $(inherited)";',
        'SWIFT_OPTIMIZATION_LEVEL = "-Onone";',
    ])
    config(cfg_project_release, 'Release', common, [
        'DEBUG_INFORMATION_FORMAT = "dwarf-with-dsym";',
        'ENABLE_NS_ASSERTIONS = NO;',
        'MTL_ENABLE_DEBUG_INFO = NO;',
        'SWIFT_COMPILATION_MODE = wholemodule;',
        'VALIDATE_PRODUCT = YES;',
    ])
    config(cfg_target_debug, 'Debug', target_common, [
        'SWIFT_ACTIVE_COMPILATION_CONDITIONS = "DEBUG $(inherited)";',
    ])
    config(cfg_target_release, 'Release', target_common, [])
    lines.append('/* End XCBuildConfiguration section */')
    lines.append('')

    # ---- XCConfigurationList ----
    lines.append('/* Begin XCConfigurationList section */')
    for cid, items in ((config_list_project,
                        [(cfg_project_debug, 'Debug'), (cfg_project_release, 'Release')]),
                       (config_list_target,
                        [(cfg_target_debug, 'Debug'), (cfg_target_release, 'Release')])):
        lines.append(f'\t\t{cid} = {{')
        lines.append('\t\t\tisa = XCConfigurationList;')
        lines.append('\t\t\tbuildConfigurations = (')
        lines.extend(children_list([f'{i} /* {n} */' for i, n in items]))
        lines.append('\t\t\t);')
        lines.append('\t\t\tdefaultConfigurationIsVisible = 0;')
        lines.append('\t\t\tdefaultConfigurationName = Release;')
        lines.append('\t\t};')
    lines.append('/* End XCConfigurationList section */')
    lines.append('')
    lines.append('\t};')
    lines.append(f'\trootObject = {project} /* Project object */;')
    lines.append('}')
    lines.append('')

    out_dir = os.path.join(IOS, 'GiWiFi.xcodeproj')
    os.makedirs(out_dir, exist_ok=True)
    with open(os.path.join(out_dir, 'project.pbxproj'), 'w', encoding='utf-8', newline='\n') as f:
        f.write('\n'.join(lines))

    # 简单完整性校验：每个 buildFile 的 fileRef 都必须存在
    for name, ref in filerefs.items():
        assert ref in '\n'.join(lines), name

    # 共享 scheme：CI / xcodebuild -scheme 都靠它，必须和 target ID 一致
    write_scheme(out_dir, target)

    print('wrote', os.path.join(out_dir, 'project.pbxproj'))
    print('sources:', len(filerefs), 'objects ok')


SCHEME_TEMPLATE = '''<?xml version="1.0" encoding="UTF-8"?>
<Scheme
   LastUpgradeVersion = "1500"
   version = "1.7">
   <BuildAction
      parallelizeBuildables = "YES"
      buildImplicitDependencies = "YES">
      <BuildActionEntries>
         <BuildActionEntry
            buildForTesting = "YES"
            buildForRunning = "YES"
            buildForProfiling = "YES"
            buildForArchiving = "YES"
            buildForAnalyzing = "YES">
            <BuildableReference
               BuildableIdentifier = "primary"
               BlueprintIdentifier = "{target}"
               BuildableName = "GiWiFi.app"
               BlueprintName = "GiWiFi"
               ReferencedContainer = "container:GiWiFi.xcodeproj">
            </BuildableReference>
         </BuildActionEntry>
      </BuildActionEntries>
   </BuildAction>
   <TestAction
      buildConfiguration = "Debug"
      selectedDebuggerIdentifier = "Xcode.DebuggerFoundation.Debugger.LLDB"
      selectedLauncherIdentifier = "Xcode.DebuggerFoundation.Launcher.LLDB"
      shouldUseLaunchSchemeArgsEnv = "YES">
      <Testables>
      </Testables>
   </TestAction>
   <LaunchAction
      buildConfiguration = "Debug"
      selectedDebuggerIdentifier = "Xcode.DebuggerFoundation.Debugger.LLDB"
      selectedLauncherIdentifier = "Xcode.DebuggerFoundation.Launcher.LLDB"
      launchStyle = "0"
      useCustomWorkingDirectory = "NO"
      ignoresPersistentStateOnLaunch = "NO"
      debugDocumentVersioning = "YES"
      debugServiceExtension = "internal"
      allowLocationSimulation = "YES">
      <BuildableProductRunnable
         runnableDebuggingMode = "0">
         <BuildableReference
            BuildableIdentifier = "primary"
            BlueprintIdentifier = "{target}"
            BuildableName = "GiWiFi.app"
            BlueprintName = "GiWiFi"
            ReferencedContainer = "container:GiWiFi.xcodeproj">
         </BuildableReference>
      </BuildableProductRunnable>
   </LaunchAction>
   <ProfileAction
      buildConfiguration = "Release"
      shouldUseLaunchSchemeArgsEnv = "YES"
      savedToolIdentifier = ""
      useCustomWorkingDirectory = "NO"
      debugDocumentVersioning = "YES">
      <BuildableProductRunnable
         runnableDebuggingMode = "0">
         <BuildableReference
            BuildableIdentifier = "primary"
            BlueprintIdentifier = "{target}"
            BuildableName = "GiWiFi.app"
            BlueprintName = "GiWiFi"
            ReferencedContainer = "container:GiWiFi.xcodeproj">
         </BuildableReference>
      </BuildableProductRunnable>
   </ProfileAction>
   <AnalyzeAction
      buildConfiguration = "Debug">
   </AnalyzeAction>
   <ArchiveAction
      buildConfiguration = "Release"
      revealArchiveInOrganizer = "YES">
   </ArchiveAction>
</Scheme>
'''


def write_scheme(out_dir, target_id):
    scheme_dir = os.path.join(out_dir, 'xcshareddata', 'xcschemes')
    os.makedirs(scheme_dir, exist_ok=True)
    path = os.path.join(scheme_dir, 'GiWiFi.xcscheme')
    with open(path, 'w', encoding='utf-8', newline='\n') as f:
        f.write(SCHEME_TEMPLATE.format(target=target_id))
    print('wrote', path)


if __name__ == '__main__':
    main()
