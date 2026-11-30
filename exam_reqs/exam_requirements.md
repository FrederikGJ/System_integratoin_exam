# Exam Project – Requirements

> **Deadline:** 3 January 2027, 23:59
> **Delivery:** One zip file per group, uploaded to the Itslearning assignment

The Second Mandatory Assignment constitutes the Exam Project.

## Groups

- The Exam Project is developed in groups of **4 or 5 students**.
- Write your names in **Groups – Exam Project.xlsx**.
- If major circumstances prevent you from working in a group, request a dispensation from Head of Education Marc Kluge (klu@ek.dk).

## Overview

Each group uses the programming language(s), framework(s), libraries, database(s) and testing tool(s) of their choice to develop **6 independent APIs** and implement an **ETL process**.

### General requirements (all APIs)

- [ ] The business scenario for each API is chosen by the students
- [ ] All APIs interact with database-stored information (database model(s) and DBMS of your choice)
- [ ] All APIs prevent **SQL injection**, **XSS** and **CSRF**
- [ ] None of the APIs or the ETL process correspond to existing class exercises or the First Mandatory Assignment, and none are simple extensions of them

---

## 1. REST

### Endpoints (at least)

- [ ] 3 × `GET` requests that retrieve **several items**
  - [ ] Must implement **search**
  - [ ] Must implement **pagination**
- [ ] 3 × `GET` requests that retrieve **one item by ID**
- [ ] 1 × `POST` request
- [ ] 1 × `PUT` request
- [ ] 1 × `DELETE` request
- [ ] A **login** endpoint
- [ ] A **logout** endpoint

### Constraints

- [ ] All mandatory RESTful constraints are satisfied, including **HATEOAS** (contextual links)
- [ ] The REST naming convention (as defined in the source and the class exercises) is followed
- [ ] The API is **versioned** (format of your choice)

### Authentication

- [ ] Authentication via **OAuth2 with JWT**
- [ ] Choose a **revocation strategy** and implement it using a **key-value store independent from the API's database**

### Tests

- [ ] Test suite in Postman (or similar)
- [ ] Includes **positive and negative** requests

---

## 2. SOAP

### Operations (at least)

- [ ] 2 operations that **read** data
- [ ] 2 operations that **change** data

### Requirements

- [ ] **WSDL** generation
- [ ] At least **2 faults** for error handling

### Tests

- [ ] Test suite in Postman (or similar)
- [ ] Includes **positive and negative** tests

---

## 3. GraphQL

### Operations (at least)

- [ ] 2 **queries**
- [ ] 2 **authentication mutations**:

  ```graphql
  type Mutation {
      login(username: String!, password: String!): String!
      logout: Boolean!
  }
  ```

  - [ ] Authentication is **bearer-token** based
  - [ ] The bearer token is **hardened via hashing**
- [ ] 2 mutations available **only for authenticated users**

### Requirements

- [ ] **SDL** schema

### Tests

- [ ] Test suite in Postman (or similar)
- [ ] Includes **positive and negative** tests

---

## 4. gRPC

### Operations (at least)

- [ ] 1 **unary** RPC
- [ ] 1 **bidirectional streaming** RPC

### Requirements

- [ ] **Protobuf** generation

### Tests

- [ ] Test suite in Postman (or similar)
- [ ] Includes **positive and negative** tests

---

## 5. WebSockets

- [ ] The **same unary and bidirectional streaming operations** as in gRPC

### Tests

- [ ] Test suite in Postman (or similar)
- [ ] Includes **positive and negative** tests

---

## 6. Server-Sent Events (SSE)

- [ ] An SSE implementation related to the **business situation of the gRPC API**

### Tests

- [ ] Test suite in Postman (or similar)

---

## ETL Process

One of the APIs (your choice) implements an ETL process with the following specification.

### Sharding

- [ ] The API implements **3 independent database shards** (DBMS and data model of your choice)
- [ ] The shards have **equivalent data structures** and contain **at least 2 related entity types** (e.g. customers and orders)
- [ ] Data is distributed across the shards using a **hash-based function**
- [ ] The API performs **read and write** operations against the shards, **automatically identifying the appropriate shard**

### ETL

- [ ] **Extract** data from all 3 shards
- [ ] **Transform** the data as necessary to fit the destination data model and **resolve potential identifier conflicts**
- [ ] **Load** the consolidated data into a **separate database**
- [ ] Repeated execution of the ETL process **does not create duplicate records**

### Checklist

- [ ] In the API, the data is distributed correctly across the shards
- [ ] API operations are correctly routed to the appropriate shard
- [ ] In the ETL process, the resulting database consolidates data from all 3 shards correctly
- [ ] Re-execution of the ETL process does not result in duplicates or missing information

---

## Deliverables

- [ ] The source code of all 6 APIs, **including the tests** (collections or similar)
- [ ] The source code of the ETL process
- [ ] If the testing tool doesn't allow exporting collections for some API type (e.g. gRPC in Postman), include **screenshots in a PDF document**

## Project Delivery

- [ ] The project is structured in **folders, one for each API**
- [ ] The ETL process lives in **its API's folder**
- [ ] Delivered to the Itslearning assignment as **a single zip file** per group
- [ ] **Do not include links** (e.g. to GitHub repositories)
- [ ] Deadline: **3 January 2027, 23:59**
