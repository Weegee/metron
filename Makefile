# SPDX-License-Identifier: GPL-3.0-or-later
JOBS := $(or $(JOBS),$(shell claude-jobs 2>/dev/null || nproc 2>/dev/null || echo 1))
JAVA_HOME ?= /usr/lib/jvm/java-17-openjdk
ANDROID_HOME ?= $(HOME)/Android/Sdk
# Robolectric runs the Compose tests on API 37 and needs Java 21 or newer.
METRON_TEST_JDK ?= $(lastword $(sort $(wildcard /usr/lib/jvm/java-2[1-9]-openjdk /usr/lib/jvm/java-[3-9][0-9]-openjdk)))
export JAVA_HOME ANDROID_HOME METRON_TEST_JDK
GRADLE := ./gradlew --console=plain --max-workers=$(JOBS)
APK := app/build/outputs/apk/debug/app-debug.apk
RELEASE_APK := app/build/outputs/apk/release/app-release.apk

.PHONY: help build test test-jdk test-host lint lint-workflows check-strings check render screenshots release release-smoke probe measure measure-phone clean
.NOTPARALLEL:

help:
	@echo "make build          build the debug APK"
	@echo "make test           run the unit and Compose tests, the manifest check and the tool tests"
	@echo "make lint           run Android lint, shellcheck and the string check"
	@echo "make lint-workflows check the GitHub Actions workflows with actionlint"
	@echo "make check-strings  check that every app text is in the English and German catalogs"
	@echo "make check          build, test, lint, check the workflows and the shrunk release build in one run"
	@echo "make render         record the screens as images in app/build/outputs/roborazzi/"
	@echo "make screenshots    record the pictures of the README and the stores from invented data (needs ImageMagick)"
	@echo "make release        build the release APK (METRON_KEYSTORE selects the key, see docs/development/release.md) and check it"
	@echo "make release-smoke  build the shrunk release APK with the debug key and check it"
	@echo "make probe          check data access on the connected phone (needs adb and an unlocked phone)"
	@echo "make measure        measure what one background run costs on the connected phone (needs adb)"
	@echo "make measure-phone  measure on the connected phone what Metron costs Android, how fast it opens and scrolls (needs adb)"
	@echo "make clean          remove the build output"

build:
	$(GRADLE) assembleDebug

GRADLE_TEST_TASKS := :core:test testDebugUnitTest

test: build test-jdk
	$(GRADLE) $(GRADLE_TEST_TASKS)
	$(MAKE) --no-print-directory test-host

test-jdk:
	@test -n "$(METRON_TEST_JDK)" || { echo "make: error: no JDK 21 or newer found for the Compose tests. Install one or set METRON_TEST_JDK." >&2; exit 1; }

test-host:
	tools/check-manifest.sh $(APK)
	python3 -I -m unittest discover -s tools/tests -t tools

lint:
	$(GRADLE) lintDebug
	shellcheck tools/*.sh
	$(MAKE) --no-print-directory check-strings

# actionlint is a Go binary, not a Gradle plugin: without it the check says so and skips.
lint-workflows:
	@if command -v actionlint >/dev/null; then actionlint; else echo "make: warning: actionlint not found, skipping lint-workflows. Install it: https://github.com/rhysd/actionlint" >&2; fi

check-strings:
	python3 -I tools/check-strings.py

# One Gradle run for build, tests and lint: Gradle configures the project once and plans all tasks together.
check: test-jdk
	$(GRADLE) assembleDebug $(GRADLE_TEST_TASKS) lintDebug
	$(MAKE) --no-print-directory test-host
	shellcheck tools/*.sh
	$(MAKE) --no-print-directory check-strings lint-workflows release-smoke

render: test-jdk
	$(GRADLE) recordRoborazziDebug

SCREENSHOTS := fastlane/metadata/android/en-US/images/phoneScreenshots
screenshots: test-jdk
	@command -v magick >/dev/null || { echo "make: error: magick not found. Install ImageMagick 7." >&2; exit 1; }
	$(GRADLE) :app:recordRoborazziDebug --tests '*StoreScreenshotTest*' --tests '*SetupScreenshotTest*'
	for name in 1_overview 2_history 3_findings 4_battery 5_app; do \
	  magick app/build/outputs/screenshots/$$name.png -strip -sampling-factor 4:4:4 -quality 90 $(SCREENSHOTS)/$$name.jpg || exit 1; \
	done
	for lang in en de; do \
	  mkdir -p docs/images/setup/$$lang || exit 1; \
	  for name in 1_levels 2_options 3_debugging 4_pairing 5_unlock 6_done; do \
	    magick app/build/outputs/screenshots/setup/$$lang/$$name.png -strip -resize 540x -quality 88 docs/images/setup/$$lang/$$name.jpg || exit 1; \
	  done; \
	done

release:
	@test -n "$(METRON_KEYSTORE)" || { echo "make: error: METRON_KEYSTORE is not set, so the APK would be unsigned. See docs/development/release.md." >&2; exit 1; }
	$(GRADLE) :app:assembleRelease
	tools/check-release.sh --cert-sha256 tools/release-cert-sha256.txt $(RELEASE_APK)

# R8 can break what the JVM tests cannot see: build the shrunk APK and check it, signed with the debug key.
release-smoke:
	$(GRADLE) -Pmetron.debugSignRelease=true :app:assembleRelease
	tools/check-release.sh --debug-key $(RELEASE_APK)

probe:
	tools/probe.sh run

# Not part of check: it needs a phone. Counts that need none are in RunCostTest.
measure:
	tools/measure-run.sh

measure-phone:
	tools/measure-phone.py

clean:
	$(GRADLE) clean
