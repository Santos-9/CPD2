JAVAC = javac
JAVA = java
SRC_DIR = src
OUT_DIR = out
MAIN_SERVER = chat.server.Server
MAIN_CLIENT = chat.client.Client

SOURCES = $(shell find $(SRC_DIR) -name "*.java")

.PHONY: all clean server client compile

all: compile

compile: $(SOURCES)
	@mkdir -p $(OUT_DIR)
	$(JAVAC) -d $(OUT_DIR) $(SOURCES)

server: compile
	$(JAVA) -cp $(OUT_DIR) $(MAIN_SERVER) $(ARGS)

client: compile
	$(JAVA) -cp $(OUT_DIR) $(MAIN_CLIENT) $(ARGS)

clean:
	rm -rf $(OUT_DIR) users.dat
