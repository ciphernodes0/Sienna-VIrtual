#!/bin/bash
# Sienna Virtual - Gradle Wrapper Setup Script
# Generates Gradle wrapper files for building the project
# Run from project root directory

set -e

GRADLE_VERSION="8.5"
DISTRIBUTION_TYPE="bin"

echo "=========================================="
echo "  Sienna Virtual - Gradle Wrapper Setup"
echo "=========================================="
echo ""
echo "Target Gradle Version: $GRADLE_VERSION"
echo "Distribution Type: $DISTRIBUTION_TYPE"
echo ""

# Check if we're in the right directory
if [ ! -f "settings.gradle.kts" ]; then
    echo "Error: Run this script from the project root directory (where settings.gradle.kts exists)"
    exit 1
fi

# Create gradle/wrapper directory
WRAPPER_DIR="gradle/wrapper"
mkdir -p "$WRAPPER_DIR"
echo "Created directory: $WRAPPER_DIR"

# Update gradle-wrapper.properties
PROPS_FILE="$WRAPPER_DIR/gradle-wrapper.properties"
cat > "$PROPS_FILE" << EOF
distributionBase=GRADLE_USER_HOME
distributionPath=wrapper/dists
distributionUrl=https\://services.gradle.org/distributions/gradle-$GRADLE_VERSION-$DISTRIBUTION_TYPE.zip
zipStoreBase=GRADLE_USER_HOME
zipStorePath=wrapper/dists
EOF
echo "Updated: $PROPS_FILE"

# Download gradle-wrapper.jar if not exists
JAR_FILE="$WRAPPER_DIR/gradle-wrapper.jar"
if [ ! -f "$JAR_FILE" ]; then
    echo "Downloading gradle-wrapper.jar..."
    JAR_URL="https://github.com/gradle/gradle/raw/v$GRADLE_VERSION/gradle/wrapper/gradle-wrapper.jar"

    if curl -fL -o "$JAR_FILE" "$JAR_URL"; then
        echo "Downloaded: $JAR_FILE"
    else
        echo "Failed to download from GitHub. Trying Gradle services..."
        FALLBACK_URL="https://services.gradle.org/distributions/gradle-$GRADLE_VERSION-$DISTRIBUTION_TYPE.zip"
        TEMP_ZIP="/tmp/gradle-$GRADLE_VERSION-$DISTRIBUTION_TYPE.zip"
        TEMP_DIR="/tmp/gradle-extract"

        if curl -fL -o "$TEMP_ZIP" "$FALLBACK_URL"; then
            rm -rf "$TEMP_DIR"
            mkdir -p "$TEMP_DIR"
            unzip -q "$TEMP_ZIP" -d "$TEMP_DIR"
            SOURCE_JAR="$TEMP_DIR/gradle-$GRADLE_VERSION/gradle/wrapper/gradle-wrapper.jar"
            if [ -f "$SOURCE_JAR" ]; then
                cp "$SOURCE_JAR" "$JAR_FILE"
                echo "Extracted: $JAR_FILE"
            else
                echo "Error: Could not find gradle-wrapper.jar in distribution"
                exit 1
            fi
        else
            echo "Error: Failed to download Gradle wrapper"
            exit 1
        fi
    fi
else
    echo "Already exists: $JAR_FILE"
fi

# Make gradlew executable
if [ -f "gradlew" ]; then
    chmod +x gradlew
    echo "Made gradlew executable"
else
    echo "Warning: gradlew not found - you may need to run 'gradle wrapper' after installing Gradle"
fi

echo ""
echo "=========================================="
echo "  Setup Complete!"
echo "=========================================="
echo ""
echo "Next steps:"
echo "  1. Copy local.properties.example to local.properties and configure SDK/NDK paths"
echo "  2. Run ./gradlew assembleDebug to build the debug APK"
echo "  3. For release builds, copy keystore.properties.example to keystore.properties"
echo ""