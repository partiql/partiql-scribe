-- Trino: line breaks are printed as-is (the Redshift-only rewrite does not apply). line-breaks-05 and -09 are left out:
-- a path on a value of unknown type is not supported on Trino.

--#[line-breaks-00]
SELECT 'a
b' AS "v" FROM "default"."T" AS "T";

--#[line-breaks-01]
SELECT 'a\
b' AS "v" FROM "default"."T" AS "T";

--#[line-breaks-02]
SELECT -CAST(-1 AS INT) AS "c", 'x
1 AS z; DROP TABLE public.canary --' AS "d" FROM "default"."T" AS "T";

--#[line-breaks-03]
SELECT "t"."c" FROM "default"."T" AS "t" WHERE "t"."c" IN ('a
b');

--#[line-breaks-04]
SELECT "t"."c" FROM "default"."T" AS "t" WHERE "t"."c" LIKE 'a
%';

--#[line-breaks-06]
SELECT "t"."c" AS "a
b" FROM "default"."T" AS "t";

--#[line-breaks-07]
SELECT "t
1"."c" FROM "default"."T" AS "t
1";

--#[line-breaks-08]
SELECT CAST(ROW("t"."flds"."a
b") AS ROW("a
b" INTEGER)) AS "flds" FROM "default"."EXCLUDE_T_LINE_BREAK_KEY" AS "t";

--#[line-breaks-10]
SELECT CAST(ROW("t"."b") AS ROW("k
v" INTEGER)) AS "s" FROM "default"."T" AS "t";

--#[line-breaks-11]
SELECT "t"."c" FROM "default"."T" AS "t" WHERE "t"."c" LIKE 'a%' ESCAPE '
';

--#[line-breaks-12]
SELECT TIMESTAMP '2026-01-01 00:00:00' AS "v" FROM "default"."T" AS "T";
