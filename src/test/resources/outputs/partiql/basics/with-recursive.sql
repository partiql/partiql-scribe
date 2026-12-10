--#[with-recursive-00]
-- Counting with UNION ALL
WITH RECURSIVE "cnt" ("n") AS ((SELECT 1 AS "n" FROM "default"."SIMPLE_T" AS "t" WHERE "t"['b'] = 0) UNION ALL (SELECT "cnt"['n'] + 1 AS "n" FROM "cnt" AS "cnt" WHERE "cnt"['n'] < 5)) SELECT "cnt"['n'] AS "n" FROM "cnt" AS "cnt";

--#[with-recursive-01]
-- Hierarchy traversal with a join
WITH RECURSIVE "reports" ("id", "name") AS ((SELECT "e"['id'] AS "id", "e"['name'] AS "name" FROM "default"."EMPLOYEE_T" AS "e" WHERE "e"['manager_id'] IS NULL) UNION ALL (SELECT "e"['id'] AS "id", "e"['name'] AS "name" FROM "default"."EMPLOYEE_T" AS "e" INNER JOIN "reports" AS "r" ON "e"['manager_id'] = "r"['id'])) SELECT "r"['id'] AS "id", "r"['name'] AS "name" FROM "reports" AS "r";

--#[with-recursive-02]
-- UNION (DISTINCT) and a column list renaming the columns of each operand
WITH RECURSIVE "managers" ("x") AS ((SELECT "e"['id'] AS "id" FROM "default"."EMPLOYEE_T" AS "e" WHERE "e"['id'] = 5) UNION DISTINCT (SELECT "e"['manager_id'] AS "manager_id" FROM "default"."EMPLOYEE_T" AS "e" INNER JOIN "managers" AS "m" ON true WHERE "e"['id'] = "m"['x'])) SELECT "m"['x'] AS "x" FROM "managers" AS "m";

--#[with-recursive-03]
-- A recursive element seeded from a non-recursive element that is defined later
WITH RECURSIVE "roots" ("id") AS (SELECT "e"['id'] AS "id" FROM "default"."EMPLOYEE_T" AS "e" WHERE "e"['manager_id'] IS NULL), "tree" ("id", "depth") AS ((SELECT "b"['id'] AS "id", 0 AS "_1" FROM "roots" AS "b") UNION ALL (SELECT "e"['id'] AS "id", "t"['depth'] + 1 AS "_1" FROM "default"."EMPLOYEE_T" AS "e" INNER JOIN "tree" AS "t" ON "e"['manager_id'] = "t"['id'])) SELECT "t"['id'] AS "id", "t"['depth'] AS "depth" FROM "tree" AS "t";

--#[with-recursive-04]
-- A recursive element referenced twice in the query
WITH RECURSIVE "cnt" ("n") AS ((SELECT 1 AS "_1" FROM "default"."SIMPLE_T" AS "t" WHERE "t"['b'] = 0) UNION ALL (SELECT "cnt"['n'] + 1 AS "_1" FROM "cnt" AS "cnt" WHERE "cnt"['n'] < 3)) SELECT "c1"['n'] AS "n1", "c2"['n'] AS "n2" FROM "cnt" AS "c1" INNER JOIN "cnt" AS "c2" ON "c1"['n'] = "c2"['n'];

--#[with-recursive-05]
-- The recursive operand is cast to the (wider) column type of the non-recursive operand
WITH RECURSIVE "cnt" ("n") AS ((SELECT CAST(1 AS BIGINT) AS "_1" FROM "default"."SIMPLE_T" AS "t" WHERE "t"['b'] = 0) UNION ALL (SELECT CAST(CAST("cnt"['n'] AS INT) + 1 AS BIGINT) AS "_1" FROM "cnt" AS "cnt" WHERE "cnt"['n'] < CAST(5 AS BIGINT))) SELECT "cnt"['n'] AS "n" FROM "cnt" AS "cnt";

--#[with-recursive-06]
-- A WITH RECURSIVE clause without a recursive element keeps RECURSIVE, as it has column lists
WITH RECURSIVE "a" ("x") AS (SELECT "t"['b'] AS "b" FROM "default"."SIMPLE_T" AS "t") SELECT "a"['x'] AS "x" FROM "a" AS "a";

--#[with-recursive-07]
-- A recursive element within a subquery
SELECT "t"['b'] AS "b" FROM "default"."SIMPLE_T" AS "t" WHERE "t"['b'] IN (WITH RECURSIVE "cnt" ("n") AS ((SELECT 0 AS "_1" FROM "default"."SIMPLE_T" AS "s" WHERE "s"['b'] = 0) UNION ALL (SELECT "cnt"['n'] + 1 AS "_1" FROM "cnt" AS "cnt" WHERE "cnt"['n'] < 1)) SELECT "cnt"['n'] AS "n" FROM "cnt" AS "cnt");

--#[with-recursive-08]
-- SELECT DISTINCT in the recursive operand of a UNION ALL
WITH RECURSIVE "cnt" ("n") AS ((SELECT 1 AS "_1" FROM "default"."SIMPLE_T" AS "t" WHERE "t"['b'] = 0) UNION ALL (SELECT DISTINCT "cnt"['n'] + 1 AS "_1" FROM "cnt" AS "cnt" WHERE "cnt"['n'] < 3)) SELECT "cnt"['n'] AS "n" FROM "cnt" AS "cnt";

--#[with-recursive-09]
-- A delimited element name, referenced with a regular name
WITH RECURSIVE "Cnt" ("n") AS ((SELECT 1 AS "_1" FROM "default"."SIMPLE_T" AS "t" WHERE "t"['b'] = 0) UNION ALL (SELECT "c"['n'] + 1 AS "_1" FROM "Cnt" AS "c" WHERE "c"['n'] < 3)) SELECT "c"['n'] AS "n" FROM "Cnt" AS "c";

--#[with-recursive-10]
-- A lateral path over the recursive reference
WITH RECURSIVE "expand" ("arr", "x", "d") AS ((SELECT "t"['array'] AS "array", 0 AS "_1", 0 AS "_2" FROM "default"."T" AS "t") UNION ALL (SELECT "e"['arr'] AS "arr", "v" AS "v", "e"['d'] + 1 AS "_1" FROM "expand" AS "e" INNER JOIN "e"['arr'] AS "v" ON true WHERE "e"['d'] < 1)) SELECT "ex"['x'] AS "x" FROM "expand" AS "ex";

--#[with-recursive-11]
-- A recursive operand selecting all the columns of a table (`e.*`), cast to the (wider) column types of the non-recursive operand
WITH RECURSIVE "r" ("id", "name", "manager_id") AS ((SELECT CAST("e"['id'] AS BIGINT) AS "id", "e"['name'] AS "name", "e"['manager_id'] AS "manager_id" FROM "default"."EMPLOYEE_T" AS "e" WHERE "e"['manager_id'] IS NULL) UNION ALL (SELECT CAST("e"['id'] AS BIGINT) AS "id", "e"['name'] AS "name", "e"['manager_id'] AS "manager_id" FROM "default"."EMPLOYEE_T" AS "e" INNER JOIN "r" AS "r" ON "e"['manager_id'] = "r"['id'])) SELECT "r"['id'] AS "id" FROM "r" AS "r";

--#[with-recursive-12]
-- A non-recursive operand that is a UNION (DISTINCT)
WITH RECURSIVE "cnt" ("n") AS (((SELECT 1 AS "_1" FROM "default"."SIMPLE_T" AS "t" WHERE "t"['b'] = 0) UNION DISTINCT (SELECT 10 AS "_1" FROM "default"."SIMPLE_T" AS "t" WHERE "t"['b'] = 0)) UNION ALL (SELECT "cnt"['n'] + 1 AS "_1" FROM "cnt" AS "cnt" WHERE "cnt"['n'] < 3)) SELECT "cnt"['n'] AS "n" FROM "cnt" AS "cnt";

--#[with-recursive-13]
-- A non-recursive operand that is an INTERSECT
WITH RECURSIVE "cnt" ("n") AS (((SELECT "t"['b'] AS "_" FROM "default"."SIMPLE_T" AS "t") INTERSECT DISTINCT (SELECT 0 AS "_" FROM "default"."SIMPLE_T" AS "t")) UNION ALL (SELECT "cnt"['n'] + 1 AS "_1" FROM "cnt" AS "cnt" WHERE "cnt"['n'] < 3)) SELECT "cnt"['n'] AS "n" FROM "cnt" AS "cnt";

--#[with-recursive-14]
-- A recursive element within a derived table
SELECT "d"['n'] AS "n" FROM (WITH RECURSIVE "cnt" ("n") AS ((SELECT 1 AS "_1" FROM "default"."SIMPLE_T" AS "t" WHERE "t"['b'] = 0) UNION ALL (SELECT "cnt"['n'] + 1 AS "_1" FROM "cnt" AS "cnt" WHERE "cnt"['n'] < 3)) SELECT "cnt"['n'] AS "n" FROM "cnt" AS "cnt") AS "d";

--#[with-recursive-15]
-- A recursive element within the query of a non-recursive element
WITH "a" AS (WITH RECURSIVE "cnt" ("n") AS ((SELECT 1 AS "_1" FROM "default"."SIMPLE_T" AS "t" WHERE "t"['b'] = 0) UNION ALL (SELECT "cnt"['n'] + 1 AS "_1" FROM "cnt" AS "cnt" WHERE "cnt"['n'] < 3)) SELECT "cnt"['n'] AS "n" FROM "cnt" AS "cnt") SELECT "a"['n'] AS "n" FROM "a" AS "a";

--#[with-recursive-16]
-- A root WITH RECURSIVE query with ORDER BY and LIMIT
WITH RECURSIVE "cnt" ("n") AS ((SELECT 1 AS "_1" FROM "default"."SIMPLE_T" AS "t" WHERE "t"['b'] = 0) UNION ALL (SELECT "cnt"['n'] + 1 AS "_1" FROM "cnt" AS "cnt" WHERE "cnt"['n'] < 5)) SELECT "cnt"['n'] AS "n" FROM "cnt" AS "cnt" ORDER BY "cnt"['n'] ASC NULLS LAST LIMIT 2;

--#[with-recursive-17]
-- A column list name whose case differs from the references
WITH RECURSIVE "cnt" ("N") AS ((SELECT 1 AS "_1" FROM "default"."SIMPLE_T" AS "t" WHERE "t"['b'] = 0) UNION ALL (SELECT "cnt"['N'] + 1 AS "_1" FROM "cnt" AS "cnt" WHERE "cnt"['N'] < 3)) SELECT "cnt"['N'] AS "n" FROM "cnt" AS "cnt";
