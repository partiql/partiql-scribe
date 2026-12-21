-- Line breaks are printed as-is on this target; the Redshift-only rewrite does not apply.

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
SELECT "t"['c'] AS "c" FROM "default"."T" AS "t" WHERE "t"['c'] IN ('a
b');

--#[line-breaks-04]
SELECT "t"['c'] AS "c" FROM "default"."T" AS "t" WHERE "t"['c'] LIKE 'a
%';

--#[line-breaks-05]
SELECT "t"['x']['a
b'] AS "v" FROM "default"."T" AS "t";

--#[line-breaks-06]
SELECT "t"['c'] AS "a
b" FROM "default"."T" AS "t";

--#[line-breaks-07]
SELECT "t
1"['c'] AS "c" FROM "default"."T" AS "t
1";

--#[line-breaks-08]
SELECT "t"['flds'] AS "flds" EXCLUDE "t".flds.j FROM "default"."EXCLUDE_T_LINE_BREAK_KEY" AS "t";

--#[line-breaks-09]
SELECT "t"['x']['a
b'] AS "v" FROM "default"."T" AS "t";

--#[line-breaks-10]
SELECT {'k
v': "t"['b']} AS "s" FROM "default"."T" AS "t";

--#[line-breaks-11]
SELECT "t"['c'] AS "c" FROM "default"."T" AS "t" WHERE "t"['c'] LIKE 'a%' ESCAPE '
';

--#[line-breaks-12]
SELECT TIMESTAMP '2026-01-01 00:00:00' AS "v" FROM "default"."T" AS "T";
