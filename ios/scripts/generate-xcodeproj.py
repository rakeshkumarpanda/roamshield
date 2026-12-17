#!/usr/bin/env python3
"""Writes ios/RoamShield.xcodeproj.

The project uses folder references that Xcode keeps in sync (Xcode 16 and later), so adding a
Swift file to ios/RoamShield or ios/CallDirectory needs no project change. Run this script only
to change targets or build settings:

    python3 ios/scripts/generate-xcodeproj.py
"""
import hashlib
import os

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
PROJ = os.path.join(ROOT, "RoamShield.xcodeproj")

VERSION = "0.1.0"
BUILD = "1"
DEPLOYMENT = "17.0"


def oid(name):
    """Stable 24 hex digit object id."""
    return hashlib.sha1(("roamshield:" + name).encode()).hexdigest()[:24].upper()


I = {n: oid(n) for n in [
    "project", "mainGroup", "productsGroup", "configGroup", "kitRef",
    "appGroupSync", "extGroupSync",
    "appProduct", "extProduct",
    "xcconfig", "appPlist", "extPlist", "appEnt", "extEnt",
    "appTarget", "extTarget",
    "appSources", "appFrameworks", "appResources", "appEmbed",
    "extSources", "extFrameworks", "extResources",
    "appKitBuild", "extKitBuild", "embedExtBuild",
    "proxy", "dependency",
    "pkgRef", "appKitDep", "extKitDep",
    "projList", "projDebug", "projRelease",
    "appList", "appDebug", "appRelease",
    "extList", "extDebug", "extRelease",
]}


def settings(d, indent="\t\t\t\t"):
    out = []
    for k in sorted(d):
        v = d[k]
        if isinstance(v, list):
            items = "".join(f"{indent}\t{q(x)},\n" for x in v)
            out.append(f"{indent}{k} = (\n{items}{indent});")
        else:
            out.append(f"{indent}{k} = {q(v)};")
    return "\n".join(out)


def q(v):
    v = str(v)
    safe = all(c.isalnum() or c in "._/" for c in v) and v != ""
    return v if safe else '"' + v.replace('"', '\\"') + '"'


project_common = {
    "ALWAYS_SEARCH_USER_PATHS": "NO",
    "ASSETCATALOG_COMPILER_GENERATE_SWIFT_ASSET_SYMBOL_EXTENSIONS": "YES",
    "CLANG_ANALYZER_NONNULL": "YES",
    "CLANG_CXX_LANGUAGE_STANDARD": "gnu++20",
    "CLANG_ENABLE_MODULES": "YES",
    "CLANG_ENABLE_OBJC_ARC": "YES",
    "CLANG_WARN_DOCUMENTATION_COMMENTS": "YES",
    "COPY_PHASE_STRIP": "NO",
    "ENABLE_STRICT_OBJC_MSGSEND": "YES",
    "ENABLE_USER_SCRIPT_SANDBOXING": "YES",
    "GCC_C_LANGUAGE_STANDARD": "gnu17",
    "GCC_NO_COMMON_BLOCKS": "YES",
    "IPHONEOS_DEPLOYMENT_TARGET": DEPLOYMENT,
    "LOCALIZATION_PREFERS_STRING_CATALOGS": "YES",
    "SDKROOT": "iphoneos",
}
project_debug = dict(project_common, **{
    "DEBUG_INFORMATION_FORMAT": "dwarf",
    "ENABLE_TESTABILITY": "YES",
    "GCC_OPTIMIZATION_LEVEL": "0",
    "GCC_PREPROCESSOR_DEFINITIONS": ["DEBUG=1", "$(inherited)"],
    "ONLY_ACTIVE_ARCH": "YES",
    "SWIFT_ACTIVE_COMPILATION_CONDITIONS": "DEBUG $(inherited)",
    "SWIFT_OPTIMIZATION_LEVEL": "-Onone",
})
project_release = dict(project_common, **{
    "DEBUG_INFORMATION_FORMAT": "dwarf-with-dsym",
    "ENABLE_NS_ASSERTIONS": "NO",
    "SWIFT_COMPILATION_MODE": "wholemodule",
    "VALIDATE_PRODUCT": "YES",
})

app = {
    "ASSETCATALOG_COMPILER_APPICON_NAME": "AppIcon",
    "ASSETCATALOG_COMPILER_GLOBAL_ACCENT_COLOR_NAME": "AccentColor",
    "CODE_SIGN_ENTITLEMENTS": "Config/RoamShield.entitlements",
    "CODE_SIGN_STYLE": "Automatic",
    "CURRENT_PROJECT_VERSION": BUILD,
    "ENABLE_PREVIEWS": "YES",
    "GENERATE_INFOPLIST_FILE": "YES",
    "INFOPLIST_FILE": "Config/RoamShield-Info.plist",
    "INFOPLIST_KEY_CFBundleDisplayName": "RoamShield",
    "INFOPLIST_KEY_LSApplicationCategoryType": "public.app-category.utilities",
    "INFOPLIST_KEY_UIApplicationSceneManifest_Generation": "YES",
    "INFOPLIST_KEY_UIApplicationSupportsIndirectInputEvents": "YES",
    "INFOPLIST_KEY_UILaunchScreen_Generation": "YES",
    "INFOPLIST_KEY_UISupportedInterfaceOrientations_iPhone": "UIInterfaceOrientationPortrait",
    "LD_RUNPATH_SEARCH_PATHS": ["$(inherited)", "@executable_path/Frameworks"],
    "MARKETING_VERSION": VERSION,
    "PRODUCT_BUNDLE_IDENTIFIER": "$(RS_BUNDLE_ID_PREFIX)",
    "PRODUCT_NAME": "$(TARGET_NAME)",
    "SUPPORTED_PLATFORMS": "iphoneos iphonesimulator",
    "SUPPORTS_MACCATALYST": "NO",
    "SWIFT_EMIT_LOC_STRINGS": "YES",
    "SWIFT_VERSION": "5.0",
    "TARGETED_DEVICE_FAMILY": "1",
}
ext = {
    "CODE_SIGN_ENTITLEMENTS": "Config/CallDirectory.entitlements",
    "CODE_SIGN_STYLE": "Automatic",
    "CURRENT_PROJECT_VERSION": BUILD,
    "GENERATE_INFOPLIST_FILE": "YES",
    "INFOPLIST_FILE": "Config/CallDirectory-Info.plist",
    "INFOPLIST_KEY_CFBundleDisplayName": "RoamShield",
    "LD_RUNPATH_SEARCH_PATHS": ["$(inherited)", "@executable_path/Frameworks", "@executable_path/../../Frameworks"],
    "MARKETING_VERSION": VERSION,
    "PRODUCT_BUNDLE_IDENTIFIER": "$(RS_BUNDLE_ID_PREFIX).CallDirectory",
    "PRODUCT_NAME": "$(TARGET_NAME)",
    "SKIP_INSTALL": "YES",
    "SUPPORTED_PLATFORMS": "iphoneos iphonesimulator",
    "SWIFT_EMIT_LOC_STRINGS": "YES",
    "SWIFT_VERSION": "5.0",
    "TARGETED_DEVICE_FAMILY": "1",
}


def config(key, name, d, base=None):
    b = f"\t\t\tbaseConfigurationReference = {I['xcconfig']} /* Signing.xcconfig */;\n" if base else ""
    return (f"\t\t{I[key]} /* {name} */ = {{\n\t\t\tisa = XCBuildConfiguration;\n{b}"
            f"\t\t\tbuildSettings = {{\n{settings(d)}\n\t\t\t}};\n\t\t\tname = {name};\n\t\t}};\n")


def conflist(key, debug, release, comment):
    return (f"\t\t{I[key]} /* Build configuration list for {comment} */ = {{\n"
            f"\t\t\tisa = XCConfigurationList;\n\t\t\tbuildConfigurations = (\n"
            f"\t\t\t\t{I[debug]} /* Debug */,\n\t\t\t\t{I[release]} /* Release */,\n\t\t\t);\n"
            f"\t\t\tdefaultConfigurationIsVisible = 0;\n\t\t\tdefaultConfigurationName = Release;\n\t\t}};\n")


pbx = f"""// !$*UTF8*$!
{{
	archiveVersion = 1;
	classes = {{
	}};
	objectVersion = 77;
	objects = {{

/* Begin PBXBuildFile section */
		{I['appKitBuild']} /* RoamShieldKit in Frameworks */ = {{isa = PBXBuildFile; productRef = {I['appKitDep']} /* RoamShieldKit */; }};
		{I['extKitBuild']} /* RoamShieldKit in Frameworks */ = {{isa = PBXBuildFile; productRef = {I['extKitDep']} /* RoamShieldKit */; }};
		{I['embedExtBuild']} /* RoamShieldCallDirectory.appex in Embed Foundation Extensions */ = {{isa = PBXBuildFile; fileRef = {I['extProduct']} /* RoamShieldCallDirectory.appex */; settings = {{ATTRIBUTES = (RemoveHeadersOnCopy, ); }}; }};
/* End PBXBuildFile section */

/* Begin PBXContainerItemProxy section */
		{I['proxy']} /* PBXContainerItemProxy */ = {{
			isa = PBXContainerItemProxy;
			containerPortal = {I['project']} /* Project object */;
			proxyType = 1;
			remoteGlobalIDString = {I['extTarget']};
			remoteInfo = RoamShieldCallDirectory;
		}};
/* End PBXContainerItemProxy section */

/* Begin PBXCopyFilesBuildPhase section */
		{I['appEmbed']} /* Embed Foundation Extensions */ = {{
			isa = PBXCopyFilesBuildPhase;
			buildActionMask = 2147483647;
			dstPath = "";
			dstSubfolderSpec = 13;
			files = (
				{I['embedExtBuild']} /* RoamShieldCallDirectory.appex in Embed Foundation Extensions */,
			);
			name = "Embed Foundation Extensions";
			runOnlyForDeploymentPostprocessing = 0;
		}};
/* End PBXCopyFilesBuildPhase section */

/* Begin PBXFileReference section */
		{I['appProduct']} /* RoamShield.app */ = {{isa = PBXFileReference; explicitFileType = wrapper.application; includeInIndex = 0; path = RoamShield.app; sourceTree = BUILT_PRODUCTS_DIR; }};
		{I['extProduct']} /* RoamShieldCallDirectory.appex */ = {{isa = PBXFileReference; explicitFileType = "wrapper.app-extension"; includeInIndex = 0; path = RoamShieldCallDirectory.appex; sourceTree = BUILT_PRODUCTS_DIR; }};
		{I['xcconfig']} /* Signing.xcconfig */ = {{isa = PBXFileReference; lastKnownFileType = text.xcconfig; path = Signing.xcconfig; sourceTree = "<group>"; }};
		{I['appPlist']} /* RoamShield-Info.plist */ = {{isa = PBXFileReference; lastKnownFileType = text.plist.xml; path = "RoamShield-Info.plist"; sourceTree = "<group>"; }};
		{I['extPlist']} /* CallDirectory-Info.plist */ = {{isa = PBXFileReference; lastKnownFileType = text.plist.xml; path = "CallDirectory-Info.plist"; sourceTree = "<group>"; }};
		{I['appEnt']} /* RoamShield.entitlements */ = {{isa = PBXFileReference; lastKnownFileType = text.plist.entitlements; path = RoamShield.entitlements; sourceTree = "<group>"; }};
		{I['extEnt']} /* CallDirectory.entitlements */ = {{isa = PBXFileReference; lastKnownFileType = text.plist.entitlements; path = CallDirectory.entitlements; sourceTree = "<group>"; }};
		{I['kitRef']} /* RoamShieldKit */ = {{isa = PBXFileReference; lastKnownFileType = wrapper; path = RoamShieldKit; sourceTree = "<group>"; }};
/* End PBXFileReference section */

/* Begin PBXFileSystemSynchronizedRootGroup section */
		{I['appGroupSync']} /* RoamShield */ = {{isa = PBXFileSystemSynchronizedRootGroup; path = RoamShield; sourceTree = "<group>"; }};
		{I['extGroupSync']} /* CallDirectory */ = {{isa = PBXFileSystemSynchronizedRootGroup; path = CallDirectory; sourceTree = "<group>"; }};
/* End PBXFileSystemSynchronizedRootGroup section */

/* Begin PBXFrameworksBuildPhase section */
		{I['appFrameworks']} /* Frameworks */ = {{
			isa = PBXFrameworksBuildPhase;
			buildActionMask = 2147483647;
			files = (
				{I['appKitBuild']} /* RoamShieldKit in Frameworks */,
			);
			runOnlyForDeploymentPostprocessing = 0;
		}};
		{I['extFrameworks']} /* Frameworks */ = {{
			isa = PBXFrameworksBuildPhase;
			buildActionMask = 2147483647;
			files = (
				{I['extKitBuild']} /* RoamShieldKit in Frameworks */,
			);
			runOnlyForDeploymentPostprocessing = 0;
		}};
/* End PBXFrameworksBuildPhase section */

/* Begin PBXGroup section */
		{I['mainGroup']} = {{
			isa = PBXGroup;
			children = (
				{I['appGroupSync']} /* RoamShield */,
				{I['extGroupSync']} /* CallDirectory */,
				{I['kitRef']} /* RoamShieldKit */,
				{I['configGroup']} /* Config */,
				{I['productsGroup']} /* Products */,
			);
			sourceTree = "<group>";
		}};
		{I['configGroup']} /* Config */ = {{
			isa = PBXGroup;
			children = (
				{I['xcconfig']} /* Signing.xcconfig */,
				{I['appPlist']} /* RoamShield-Info.plist */,
				{I['appEnt']} /* RoamShield.entitlements */,
				{I['extPlist']} /* CallDirectory-Info.plist */,
				{I['extEnt']} /* CallDirectory.entitlements */,
			);
			path = Config;
			sourceTree = "<group>";
		}};
		{I['productsGroup']} /* Products */ = {{
			isa = PBXGroup;
			children = (
				{I['appProduct']} /* RoamShield.app */,
				{I['extProduct']} /* RoamShieldCallDirectory.appex */,
			);
			name = Products;
			sourceTree = "<group>";
		}};
/* End PBXGroup section */

/* Begin PBXNativeTarget section */
		{I['appTarget']} /* RoamShield */ = {{
			isa = PBXNativeTarget;
			buildConfigurationList = {I['appList']} /* Build configuration list for PBXNativeTarget "RoamShield" */;
			buildPhases = (
				{I['appSources']} /* Sources */,
				{I['appFrameworks']} /* Frameworks */,
				{I['appResources']} /* Resources */,
				{I['appEmbed']} /* Embed Foundation Extensions */,
			);
			buildRules = (
			);
			dependencies = (
				{I['dependency']} /* PBXTargetDependency */,
			);
			fileSystemSynchronizedGroups = (
				{I['appGroupSync']} /* RoamShield */,
			);
			name = RoamShield;
			packageProductDependencies = (
				{I['appKitDep']} /* RoamShieldKit */,
			);
			productName = RoamShield;
			productReference = {I['appProduct']} /* RoamShield.app */;
			productType = "com.apple.product-type.application";
		}};
		{I['extTarget']} /* RoamShieldCallDirectory */ = {{
			isa = PBXNativeTarget;
			buildConfigurationList = {I['extList']} /* Build configuration list for PBXNativeTarget "RoamShieldCallDirectory" */;
			buildPhases = (
				{I['extSources']} /* Sources */,
				{I['extFrameworks']} /* Frameworks */,
				{I['extResources']} /* Resources */,
			);
			buildRules = (
			);
			dependencies = (
			);
			fileSystemSynchronizedGroups = (
				{I['extGroupSync']} /* CallDirectory */,
			);
			name = RoamShieldCallDirectory;
			packageProductDependencies = (
				{I['extKitDep']} /* RoamShieldKit */,
			);
			productName = RoamShieldCallDirectory;
			productReference = {I['extProduct']} /* RoamShieldCallDirectory.appex */;
			productType = "com.apple.product-type.app-extension";
		}};
/* End PBXNativeTarget section */

/* Begin PBXProject section */
		{I['project']} /* Project object */ = {{
			isa = PBXProject;
			attributes = {{
				BuildIndependentTargetsInParallel = 1;
				LastSwiftUpdateCheck = 1600;
				LastUpgradeCheck = 1600;
				TargetAttributes = {{
					{I['appTarget']} = {{
						CreatedOnToolsVersion = 16.0;
					}};
					{I['extTarget']} = {{
						CreatedOnToolsVersion = 16.0;
					}};
				}};
			}};
			buildConfigurationList = {I['projList']} /* Build configuration list for PBXProject "RoamShield" */;
			developmentRegion = en;
			hasScannedForEncodings = 0;
			knownRegions = (
				en,
				Base,
			);
			mainGroup = {I['mainGroup']};
			minimizedProjectReferenceProxies = 1;
			packageReferences = (
				{I['pkgRef']} /* XCLocalSwiftPackageReference "RoamShieldKit" */,
			);
			preferredProjectObjectVersion = 77;
			productRefGroup = {I['productsGroup']} /* Products */;
			projectDirPath = "";
			projectRoot = "";
			targets = (
				{I['appTarget']} /* RoamShield */,
				{I['extTarget']} /* RoamShieldCallDirectory */,
			);
		}};
/* End PBXProject section */

/* Begin PBXResourcesBuildPhase section */
		{I['appResources']} /* Resources */ = {{
			isa = PBXResourcesBuildPhase;
			buildActionMask = 2147483647;
			files = (
			);
			runOnlyForDeploymentPostprocessing = 0;
		}};
		{I['extResources']} /* Resources */ = {{
			isa = PBXResourcesBuildPhase;
			buildActionMask = 2147483647;
			files = (
			);
			runOnlyForDeploymentPostprocessing = 0;
		}};
/* End PBXResourcesBuildPhase section */

/* Begin PBXSourcesBuildPhase section */
		{I['appSources']} /* Sources */ = {{
			isa = PBXSourcesBuildPhase;
			buildActionMask = 2147483647;
			files = (
			);
			runOnlyForDeploymentPostprocessing = 0;
		}};
		{I['extSources']} /* Sources */ = {{
			isa = PBXSourcesBuildPhase;
			buildActionMask = 2147483647;
			files = (
			);
			runOnlyForDeploymentPostprocessing = 0;
		}};
/* End PBXSourcesBuildPhase section */

/* Begin PBXTargetDependency section */
		{I['dependency']} /* PBXTargetDependency */ = {{
			isa = PBXTargetDependency;
			target = {I['extTarget']} /* RoamShieldCallDirectory */;
			targetProxy = {I['proxy']} /* PBXContainerItemProxy */;
		}};
/* End PBXTargetDependency section */

/* Begin XCBuildConfiguration section */
{config('projDebug', 'Debug', project_debug)}{config('projRelease', 'Release', project_release)}{config('appDebug', 'Debug', app, True)}{config('appRelease', 'Release', app, True)}{config('extDebug', 'Debug', ext, True)}{config('extRelease', 'Release', ext, True)}/* End XCBuildConfiguration section */

/* Begin XCConfigurationList section */
{conflist('projList', 'projDebug', 'projRelease', 'PBXProject "RoamShield"')}{conflist('appList', 'appDebug', 'appRelease', 'PBXNativeTarget "RoamShield"')}{conflist('extList', 'extDebug', 'extRelease', 'PBXNativeTarget "RoamShieldCallDirectory"')}/* End XCConfigurationList section */

/* Begin XCLocalSwiftPackageReference section */
		{I['pkgRef']} /* XCLocalSwiftPackageReference "RoamShieldKit" */ = {{
			isa = XCLocalSwiftPackageReference;
			relativePath = RoamShieldKit;
		}};
/* End XCLocalSwiftPackageReference section */

/* Begin XCSwiftPackageProductDependency section */
		{I['appKitDep']} /* RoamShieldKit */ = {{
			isa = XCSwiftPackageProductDependency;
			productName = RoamShieldKit;
		}};
		{I['extKitDep']} /* RoamShieldKit */ = {{
			isa = XCSwiftPackageProductDependency;
			productName = RoamShieldKit;
		}};
/* End XCSwiftPackageProductDependency section */
	}};
	rootObject = {I['project']} /* Project object */;
}}
"""

scheme = f"""<?xml version="1.0" encoding="UTF-8"?>
<Scheme
   LastUpgradeVersion = "1600"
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
               BlueprintIdentifier = "{I['appTarget']}"
               BuildableName = "RoamShield.app"
               BlueprintName = "RoamShield"
               ReferencedContainer = "container:RoamShield.xcodeproj">
            </BuildableReference>
         </BuildActionEntry>
      </BuildActionEntries>
   </BuildAction>
   <TestAction
      buildConfiguration = "Debug"
      selectedDebuggerIdentifier = "Xcode.DebuggerFoundation.Debugger.LLDB"
      selectedLauncherIdentifier = "Xcode.DebuggerFoundation.Launcher.LLDB"
      shouldUseLaunchSchemeArgsEnv = "YES">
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
            BlueprintIdentifier = "{I['appTarget']}"
            BuildableName = "RoamShield.app"
            BlueprintName = "RoamShield"
            ReferencedContainer = "container:RoamShield.xcodeproj">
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
            BlueprintIdentifier = "{I['appTarget']}"
            BuildableName = "RoamShield.app"
            BlueprintName = "RoamShield"
            ReferencedContainer = "container:RoamShield.xcodeproj">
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
"""

os.makedirs(os.path.join(PROJ, "xcshareddata", "xcschemes"), exist_ok=True)
with open(os.path.join(PROJ, "project.pbxproj"), "w") as f:
    f.write(pbx)
with open(os.path.join(PROJ, "xcshareddata", "xcschemes", "RoamShield.xcscheme"), "w") as f:
    f.write(scheme)
print("Wrote", PROJ)
