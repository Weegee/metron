# SPDX-License-Identifier: GPL-3.0-or-later
JOBS := $(or $(JOBS),$(shell claude-jobs 2>/dev/null || nproc 2>/dev/null || echo 1))
JAVA_HOME ?= /usr/lib/jvm/java-17-openjdk
ANDROID_HOME ?= $(HOME)/Android/Sdk
# Robolectric runs the Compose tests on API 37 and needs Java 21 or newer.
METRON_TEST_JDK ?= $(lastword $(sort $(wildcard /usr/lib/jvm/java-2[1-9]-openjdk /usr/lib/jvm/java-[3-9][0-9]-openjdk)))
export JAVA_HOME ANDROID_HOME METRON_TEST_JDK
GRADLE := ./gradlew --console=plain --max-workers=$(JOBS)
APK := app/build/outputs/apk/debug/app-debug.apk

.PHONY: help build test test-jdk test-host lint check-strings check render release-smoke probe clean
.NOTPARALLEL:

help:
	@echo "make build          build the debug APK"
	@echo "make test           run the unit and Compose tests, the manifest check and the tool tests"
	@echo "make lint           run Android lint, shellcheck and the string check"
	@echo "make check-strings  check that every app text is in the English and German catalogs"
	@echo "make check          build, test, lint and the shrunk release build in one run"
	@echo "make render         record the screens as images in app/build/outputs/roborazzi/"
	@echo "make release-smoke  build the shrunk release APK with the debug key"
	@echo "make probe          check data access on the connected phone (needs adb and an unlocked phone)"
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

check-strings:
	python3 -I tools/check-strings.py

# One Gradle run for build, tests and lint: Gradle configures the project once and plans all tasks together.
check: test-jdk
	$(GRADLE) assembleDebug $(GRADLE_TEST_TASKS) lintDebug
	$(MAKE) --no-print-directory test-host
	shellcheck tools/*.sh
	$(MAKE) --no-print-directory check-strings release-smoke

render: test-jdk
	$(GRADLE) recordRoborazziDebug

# R8 can break what the JVM tests cannot see: build the shrunk APK, signed with the debug key.
release-smoke:
	$(GRADLE) -Pmetron.debugSignRelease=true :app:assembleRelease

probe:
	tools/probe.sh run

clean:
	$(GRADLE) clean
