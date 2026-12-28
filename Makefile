SOURCES := $(wildcard src/versionwitness/*.java)

.PHONY: all test demo ui clean

all: build/.compiled

build/.compiled: $(SOURCES)
	mkdir -p build/classes
	javac --release 17 -Xlint:all -Werror -d build/classes $(SOURCES)
	touch build/.compiled

test: all
	java -cp build/classes versionwitness.SelfTest

demo: all
	java -cp build/classes versionwitness.Main demo build/demo

ui: all
	java -cp build/classes versionwitness.Main ui

clean:
	rm -rf build
