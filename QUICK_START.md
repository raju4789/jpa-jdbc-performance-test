# 🚀 Quick Start Guide

Get up and running in **2 minutes**!

---

## ✅ Prerequisites Check

```bash
# Check Java
java -version  # Should show Java 17+

# Check Docker
docker --version  # Docker should be running

# Check Maven
./mvnw --version  # Maven wrapper is included
```

---

## 🏃 Run in 3 Commands

### 1. Start Database
```bash
docker-compose up -d
```

Wait 10 seconds for PostgreSQL to start.

### 2. Start Application
```bash
./mvnw spring-boot:run
```

Wait 15 seconds for application to start.

### 3. Test It Works
```bash
curl http://localhost:8080/actuator/health
# Should return: {"status":"UP"}
```

**That's it! You're running!** ✅

---

## 🧪 Run Your First Test

### Test 1: Bulk Insert (Quick Demo)
```bash
curl -X POST "http://localhost:8080/api/performance/scenario1/bulk-insert?recordCount=1000"
```

**What it does:**
- Inserts 1,000 products using 4 different methods
- Shows which is fastest
- Takes ~2 seconds

**Expected Result:**
- JDBC Batch is fastest (~10ms for 1,000 records)
- JPA Individual is slowest (~900ms for 1,000 records)

---

## 🌐 Access Web Interfaces

- **Home Page**: http://localhost:8080/api/performance/
- **Swagger UI**: http://localhost:8080/swagger-ui.html
- **Health Check**: http://localhost:8080/actuator/health

---

## 🎯 Quick Test Scenarios

### Scenario 1: Bulk Insert (1 minute)
```bash
curl -X POST "http://localhost:8080/api/performance/scenario1/bulk-insert?recordCount=5000"
```

### Scenario 2: N+1 Problem (30 seconds)
```bash
curl -X POST "http://localhost:8080/api/performance/scenario2/n-plus-one?orderCount=50&itemsPerOrder=5"
```

### Scenario 4: Single CRUD (30 seconds)
```bash
curl -X POST "http://localhost:8080/api/performance/scenario4/single-crud?operationCount=500"
```

---

## 🧹 Cleanup

Remove all test data:
```bash
curl -X POST "http://localhost:8080/api/performance/cleanup"
```

---

## 🛑 Stop Everything

```bash
# Stop application (Ctrl+C in terminal)

# Stop database
docker-compose down
```

---

## 📖 What's Next?

- **Learn more**: Read [README.md](./README.md) - Complete guide with all results
- **See all tests**: Run the test scenarios in README.md

---

## 🐛 Troubleshooting

### Port 8080 already in use?
```bash
# Find and kill the process
lsof -i :8080
kill -9 <PID>
```

### Database connection failed?
```bash
# Check Docker is running
docker ps

# Restart database
docker-compose restart
```

### Maven not found?
```bash
# The project includes Maven Wrapper
# Just use ./mvnw instead of mvn
./mvnw spring-boot:run
```

---

**That's all you need to get started!** 🎉

