#!/bin/bash

# Build verification script for HealthCommerce AWS Stack
# This script verifies all Maven modules compile successfully

echo "════════════════════════════════════════════════════════════"
echo "  HealthCommerce AWS Stack - Build Verification"
echo "════════════════════════════════════════════════════════════"
echo ""

# Colors
GREEN='\033[0;32m'
RED='\033[0;31m'
YELLOW='\033[1;33m'
NC='\033[0m'

# Get project root
PROJECT_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
cd "$PROJECT_ROOT"

echo "Project Root: $PROJECT_ROOT"
echo ""

# Verify Maven is installed
if ! command -v mvn &> /dev/null; then
    echo -e "${RED}❌ Maven not found${NC}"
    exit 1
fi

echo -e "${YELLOW}🔨 Starting Maven clean install...${NC}"
echo ""

# Run Maven build
mvn clean install -DskipTests 2>&1 | tee /tmp/build.log

# Check build result
if grep -q "BUILD SUCCESS" /tmp/build.log; then
    echo ""
    echo "════════════════════════════════════════════════════════════"
    echo -e "${GREEN}✅ BUILD SUCCESSFUL${NC}"
    echo "════════════════════════════════════════════════════════════"

    # Count modules
    MODULE_COUNT=$(grep -c "BUILD SUCCESS" /tmp/build.log)
    echo -e "${GREEN}✅ $MODULE_COUNT modules built successfully${NC}"
    echo ""

    # Extract module names
    echo "Modules:"
    grep "BUILD SUCCESS" /tmp/build.log | while read line; do
        MODULE=$(echo "$line" | awk '{print $1}')
        TIME=$(echo "$line" | awk '{print $NF}')
        echo -e "  ${GREEN}✅${NC} $MODULE ($TIME)"
    done

    echo ""
    echo "════════════════════════════════════════════════════════════"
    echo -e "${GREEN}🎉 All projects compiled successfully!${NC}"
    echo "════════════════════════════════════════════════════════════"
    exit 0
else
    echo ""
    echo "════════════════════════════════════════════════════════════"
    echo -e "${RED}❌ BUILD FAILED${NC}"
    echo "════════════════════════════════════════════════════════════"

    # Show errors
    echo ""
    echo "Errors found:"
    grep -A 3 "ERROR" /tmp/build.log | head -30
    exit 1
fi

