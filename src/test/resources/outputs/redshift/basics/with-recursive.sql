--#[with-recursive-00]
-- Counting with UNION ALL
WITH RECURSIVE "cnt" ("n") AS ((SELECT 1 AS "n" FROM "default"."SIMPLE_T" AS "t" WHERE "t"."b" = 0) UNION ALL (SELECT "cnt"."n" + 1 AS "n" FROM "cnt" AS "cnt" WHERE "cnt"."n" < 5)) SELECT "cnt"."n" FROM "cnt" AS "cnt";

--#[with-recursive-01]
-- Hierarchy traversal with a join
WITH RECURSIVE "reports" ("id", "name") AS ((SELECT "e"."id", "e"."name" FROM "default"."EMPLOYEE_T" AS "e" WHERE "e"."manager_id" IS NULL) UNION ALL (SELECT "e"."id", "e"."name" FROM "default"."EMPLOYEE_T" AS "e" INNER JOIN "reports" AS "r" ON "e"."manager_id" = "r"."id")) SELECT "r"."id", "r"."name" FROM "reports" AS "r";

-- UNION (DISTINCT) and a column list renaming the columns of each operand
-- ERROR: Redshift does not support UNION (DISTINCT) in a recursive common table expression.
--#[with-recursive-02]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION}];

--#[with-recursive-03]
-- A recursive element seeded from a non-recursive element that is defined later
WITH RECURSIVE "roots" ("id") AS (SELECT "e"."id" FROM "default"."EMPLOYEE_T" AS "e" WHERE "e"."manager_id" IS NULL), "tree" ("id", "depth") AS ((SELECT "b"."id", 0 AS "_1" FROM "roots" AS "b") UNION ALL (SELECT "e"."id", "t"."depth" + 1 AS "_1" FROM "default"."EMPLOYEE_T" AS "e" INNER JOIN "tree" AS "t" ON "e"."manager_id" = "t"."id")) SELECT "t"."id", "t"."depth" FROM "tree" AS "t";

--#[with-recursive-04]
-- A recursive element referenced twice in the query
WITH RECURSIVE "cnt" ("n") AS ((SELECT 1 AS "_1" FROM "default"."SIMPLE_T" AS "t" WHERE "t"."b" = 0) UNION ALL (SELECT "cnt"."n" + 1 AS "_1" FROM "cnt" AS "cnt" WHERE "cnt"."n" < 3)) SELECT "c1"."n" AS "n1", "c2"."n" AS "n2" FROM "cnt" AS "c1" INNER JOIN "cnt" AS "c2" ON "c1"."n" = "c2"."n";

--#[with-recursive-05]
-- The recursive operand is cast to the (wider) column type of the non-recursive operand
WITH RECURSIVE "cnt" ("n") AS ((SELECT CAST(1 AS BIGINT) AS "_1" FROM "default"."SIMPLE_T" AS "t" WHERE "t"."b" = 0) UNION ALL (SELECT CAST(CAST("cnt"."n" AS INT) + 1 AS BIGINT) AS "_1" FROM "cnt" AS "cnt" WHERE "cnt"."n" < CAST(5 AS BIGINT))) SELECT "cnt"."n" FROM "cnt" AS "cnt";

--#[with-recursive-06]
-- A WITH RECURSIVE clause without a recursive element keeps RECURSIVE, as it has column lists
WITH RECURSIVE "a" ("x") AS (SELECT "t"."b" FROM "default"."SIMPLE_T" AS "t") SELECT "a"."x" FROM "a" AS "a";

-- A recursive element within a subquery
-- ERROR: Redshift does not support a recursive common table expression within a subquery.
--#[with-recursive-07]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION}];

-- SELECT DISTINCT in the recursive operand of a UNION ALL
-- ERROR: Redshift does not support DISTINCT in the recursive operand of a recursive common table expression.
--#[with-recursive-08]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION}];

--#[with-recursive-09]
-- A delimited element name, referenced with a regular name
WITH RECURSIVE "Cnt" ("n") AS ((SELECT 1 AS "_1" FROM "default"."SIMPLE_T" AS "t" WHERE "t"."b" = 0) UNION ALL (SELECT "c"."n" + 1 AS "_1" FROM "Cnt" AS "c" WHERE "c"."n" < 3)) SELECT "c"."n" FROM "Cnt" AS "c";

-- A lateral path over the recursive reference
-- ERROR: Redshift does not support a lateral join (unnesting) in the recursive operand of a recursive common table expression.
--#[with-recursive-10]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION}];

--#[with-recursive-11]
-- A recursive operand selecting all the columns of a table (`e.*`), cast to the (wider) column types of the non-recursive operand
WITH RECURSIVE "r" ("id", "name", "manager_id") AS ((SELECT CAST("e"."id" AS BIGINT), "e"."name", "e"."manager_id" FROM "default"."EMPLOYEE_T" AS "e" WHERE "e"."manager_id" IS NULL) UNION ALL (SELECT CAST("e"."id" AS BIGINT), "e"."name", "e"."manager_id" FROM "default"."EMPLOYEE_T" AS "e" INNER JOIN "r" AS "r" ON "e"."manager_id" = "r"."id")) SELECT "r"."id" FROM "r" AS "r";

-- A non-recursive operand that is a UNION (DISTINCT)
-- ERROR: Redshift does not support a non-recursive operand that is a set operation in a recursive common table expression.
--#[with-recursive-12]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION}];

-- A non-recursive operand that is an INTERSECT
-- ERROR: Redshift does not support a non-recursive operand that is a set operation in a recursive common table expression.
--#[with-recursive-13]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION}];

-- A recursive element within a derived table
-- ERROR: Redshift does not support a recursive common table expression within a subquery.
--#[with-recursive-14]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION}];

-- A recursive element within the query of a non-recursive element
-- ERROR: Redshift does not support a recursive common table expression within a subquery.
--#[with-recursive-15]
[ScribeException{code=UNSUPPORTED_PLAN_TO_AST_CONVERSION}];

--#[with-recursive-16]
-- A root WITH RECURSIVE query with ORDER BY and LIMIT
WITH RECURSIVE "cnt" ("n") AS ((SELECT 1 AS "_1" FROM "default"."SIMPLE_T" AS "t" WHERE "t"."b" = 0) UNION ALL (SELECT "cnt"."n" + 1 AS "_1" FROM "cnt" AS "cnt" WHERE "cnt"."n" < 5)) SELECT "cnt"."n" FROM "cnt" AS "cnt" ORDER BY "cnt"."n" ASC NULLS LAST LIMIT 2;

--#[with-recursive-17]
-- A column list name whose case differs from the references
WITH RECURSIVE "cnt" ("N") AS ((SELECT 1 AS "_1" FROM "default"."SIMPLE_T" AS "t" WHERE "t"."b" = 0) UNION ALL (SELECT "cnt"."N" + 1 AS "_1" FROM "cnt" AS "cnt" WHERE "cnt"."N" < 3)) SELECT "cnt"."N" AS "n" FROM "cnt" AS "cnt";
