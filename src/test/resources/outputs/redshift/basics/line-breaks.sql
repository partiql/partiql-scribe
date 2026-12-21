--#[line-breaks-00]
SELECT ('a' || CHR(10) || 'b') AS "v" FROM "default"."T" AS "T";

--#[line-breaks-01]
SELECT ('a\\' || CHR(10) || 'b') AS "v" FROM "default"."T" AS "T";

--#[line-breaks-02]
SELECT -CAST(-1 AS INT) AS "c", ('x' || CHR(10) || '1 AS z; DROP TABLE public.canary --') AS "d" FROM "default"."T" AS "T";

--#[line-breaks-03]
SELECT "t"."c" FROM "default"."T" AS "t" WHERE "t"."c" IN (('a' || CHR(10) || 'b'));

--#[line-breaks-04]
SELECT "t"."c" FROM "default"."T" AS "t" WHERE "t"."c" LIKE ('a' || CHR(10) || '%');

--#[line-breaks-05]
[ScribeException{code=UNSUPPORTED_AST_TO_TEXT_CONVERSION}];

--#[line-breaks-06]
[ScribeException{code=UNSUPPORTED_AST_TO_TEXT_CONVERSION}];

--#[line-breaks-07]
[ScribeException{code=UNSUPPORTED_AST_TO_TEXT_CONVERSION}];

--#[line-breaks-08]
[ScribeException{code=UNSUPPORTED_AST_TO_TEXT_CONVERSION}];
