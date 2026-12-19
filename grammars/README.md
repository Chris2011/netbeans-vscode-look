# Tree-sitter grammars

The explorer shows classes, functions and keys of files with [tree-sitter](https://tree-sitter.github.io). The binding is
the project's own `io.github.tree-sitter:ktreesitter-jvm` (MIT, JDK 17). Grammars come only from the organizations
[tree-sitter](https://github.com/tree-sitter) and [tree-sitter-grammars](https://github.com/tree-sitter-grammars), at the
commits in `grammars.txt` (licenses there, too).

```
python grammars/build.py <folder for the sources>
```

builds the libraries for the machine it runs on into `src/main/resources/.../structure/grammars/<os>-<arch>/`. So far there
are those for Windows x64; without them a file type is read through NetBeans' `StructureProvider`, where a module has one.

A new language: a line in `grammars.txt`, its file names in `Grammars.java`, a query in `structure/queries/<language>.scm`.
