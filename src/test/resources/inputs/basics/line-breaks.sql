-- Carriage returns and line feeds inside quoted tokens (Redshift: line breaks in strings become CHR(), identifiers are rejected).

--#[line-breaks-00]
-- line feed in a string literal
SELECT 'a
b' AS v FROM T;

--#[line-breaks-01]
-- line feed next to a backslash: the backslash is doubled, the line feed becomes CHR(10)
SELECT 'a\
b' AS v FROM T;

--#[line-breaks-02]
-- negated integer expression before a string with a line feed (the shape Redshift misreads when the line feed is raw)
SELECT -(CAST(-1 AS INT)) AS c, 'x
1 AS z; DROP TABLE public.canary --' AS d FROM T;

--#[line-breaks-03]
-- line feed in an IN list
SELECT t.c AS c FROM T AS t WHERE t.c IN ('a
b');

--#[line-breaks-04]
-- line feed in a LIKE pattern
SELECT t.c AS c FROM T AS t WHERE t.c LIKE 'a
%';

--#[line-breaks-05]
-- line feed in a path step
SELECT t.x."a
b" AS v FROM T AS t;

--#[line-breaks-06]
-- line feed in a SELECT alias
SELECT t.c AS "a
b" FROM T AS t;

--#[line-breaks-07]
-- line feed in a FROM alias
SELECT "t
1".c AS c FROM T AS "t
1";

--#[line-breaks-08]
-- EXCLUDE keeps a field whose name has a line feed (OBJECT_TRANSFORM needs constant paths)
SELECT * EXCLUDE t.flds.j FROM EXCLUDE_T_LINE_BREAK_KEY AS t;

--#[line-breaks-09]
-- line feed in a path element, which Redshift prints as a path field
SELECT t.x['a
b'] AS v FROM T AS t;

--#[line-breaks-10]
-- line feed in a struct key, which Redshift prints as an OBJECT key
SELECT {'k
v': t.b} AS s FROM T AS t;

--#[line-breaks-11]
-- line feed as the LIKE escape character
SELECT t.c AS c FROM T AS t WHERE t.c LIKE 'a%' ESCAPE '
';

--#[line-breaks-12]
-- line feed in a timestamp literal (the planner normalizes the value, so the output has none)
SELECT TIMESTAMP '2026-01-01
00:00:00' AS v FROM T;
