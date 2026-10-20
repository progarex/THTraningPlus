SHELL := /bin/bash
ROOT := $(dir $(abspath $(lastword $(MAKEFILE_LIST))))
FLUTTER ?= flutter
DART ?= dart

.PHONY: help platforms dependencies format-check analyze test verify android admin

help:
	@printf '%s\n' \
	  'Use Flutter 3.47.7 (Dart 3.13.5).' \
	  'make platforms       Generate native/web runners with flutter create.' \
	  'make dependencies    Resolve packages (requires registry access).' \
	  'make verify          Formatting, analysis, domain and widget tests.' \
	  'make android         Build Android debug APK.' \
	  'make admin           Build web admin with SUPABASE_URL and SUPABASE_ANON_KEY.'

platforms:
	cd "$(ROOT)" && $(FLUTTER) create --no-pub --platforms=android,ios --org dev.trainingplus --project-name training_mobile apps/mobile
	cd "$(ROOT)" && $(FLUTTER) create --no-pub --platforms=web --org dev.trainingplus --project-name training_admin apps/admin

dependencies:
	cd "$(ROOT)packages/training_domain" && $(DART) pub get
	cd "$(ROOT)apps/mobile" && $(FLUTTER) pub get
	cd "$(ROOT)apps/admin" && $(FLUTTER) pub get

format-check:
	$(DART) format --output=none --set-exit-if-changed "$(ROOT)packages/training_domain/lib" "$(ROOT)packages/training_domain/test" "$(ROOT)apps/mobile/lib" "$(ROOT)apps/mobile/test" "$(ROOT)apps/admin/lib" "$(ROOT)apps/admin/test"

analyze:
	cd "$(ROOT)packages/training_domain" && $(DART) analyze --fatal-infos
	cd "$(ROOT)apps/mobile" && $(FLUTTER) analyze --fatal-infos
	cd "$(ROOT)apps/admin" && $(FLUTTER) analyze --fatal-infos

test:
	cd "$(ROOT)packages/training_domain" && $(DART) test
	cd "$(ROOT)apps/mobile" && $(FLUTTER) test
	cd "$(ROOT)apps/admin" && $(FLUTTER) test

verify: format-check analyze test

android:
	cd "$(ROOT)apps/mobile" && $(FLUTTER) build apk --debug

admin:
	@test -n "$$SUPABASE_URL" && test -n "$$SUPABASE_ANON_KEY" || \
	  { printf '%s\n' 'Set SUPABASE_URL and the public Supabase anon/publishable key.'; exit 1; }
	cd "$(ROOT)apps/admin" && $(FLUTTER) build web \
	  --dart-define="SUPABASE_URL=$$SUPABASE_URL" \
	  --dart-define="SUPABASE_ANON_KEY=$$SUPABASE_ANON_KEY"
