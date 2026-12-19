package io.github.chris2011.netbeans.plugins.vscodelook.structure;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import java.util.List;
import org.junit.Assume;
import org.junit.Before;
import org.junit.Test;

/** What the explorer shows of a file, read with the real grammars (libraries of this machine). */
public class FileStructureTest {

    @Before
    public void librariesForThisMachine() {
        Assume.assumeNotNull(Grammars.of("a.java"));
    }

    private static void is(String file, String source, String... lines) {
        String grammar = Grammars.of(file);
        assertNotNull(file, grammar);
        assertEquals(file, String.join("\n", lines) + "\n", Symbol.print(FileStructure.parse(source, grammar), ""));
    }

    @Test
    public void everyGrammarLoadsWithItsQuery() {
        for (String g : Grammars.all()) {
            assertNotNull(g, Grammars.load(g));
        }
        assertNull("no grammar", Grammars.of("a.bin"));
        assertEquals("make", Grammars.of("Makefile"));
    }

    /** A library that is unloaded would end the IDE, not only this test. */
    @Test
    public void grammarsSurviveGarbageCollection() throws Exception {
        for (int i = 0; i < 5; i++) {
            for (String g : Grammars.all()) {
                FileStructure.parse("class A { }\n# x\na: 1\n", g);
            }
            System.gc();
            Thread.sleep(100);
        }
    }

    @Test
    public void java() {
        is("A.java", "package a.b;\npublic class A<T> {\n  private int x, y;\n  A(int x) {}\n  List<String> m(String s,\n      int i) { return null; }\n"
                + "  enum E { ONE, TWO }\n  interface I { void run(); }\n  record R(int a) {}\n}\n",
                "namespace a.b", "class A", "  field x : int", "  field y : int", "  constructor A(int x)",
                "  method m(String s, int i) : List<String>", "  enum E", "    member ONE", "    member TWO", "  interface I",
                "    method run() : void", "  class R(int a)");
    }

    @Test
    public void javaScriptAndTypeScript() {
        is("a.js", "class A { #p = 1; go(x) {} handler = () => 1; }\nfunction f(a, b) {}\nconst g = (x) => x;\nexport const N = 1;\n"
                + "module.exports.run = function (a) {};\nconst o = { m: () => 1 };\n",
                "class A", "  field #p", "  method go(x)", "  method handler()", "function f(a, b)", "function g(x)", "variable N",
                "function run(a)", "variable o", "  method m()");
        is("a.ts", "export interface P { id: number; load(a: string): Promise<void>; }\nenum E { A, B = 2 }\ntype T = string;\n"
                + "abstract class C { private n: number = 1; abstract go(): void; run(x: T): E { return E.A; } }\n"
                + "namespace N { export function f(): void {} }\n",
                "interface P", "  property id : number", "  method load(a: string) : Promise<void>", "enum E", "  member A", "  member B",
                "type T", "class C", "  field n : number", "  method go() : void", "  method run(x: T) : E", "namespace N",
                "  function f() : void");
        is("a.tsx", "const App = () => <div/>;\n", "function App()");
    }

    @Test
    public void pythonPhpRuby() {
        is("a.py", "X = 1\nclass A(B):\n    n: int = 0\n    def go(self, a) -> int:\n        return 1\nasync def f(): pass\n",
                "variable X", "class A", "  field n : int", "  method go(self, a) : int", "function f()");
        is("a.php", "<?php\nnamespace App;\nclass A { const K = 1; private ?int $x = 1; public function go(int $a): string { return ''; } }\n"
                + "function f() {}\nenum E { case One; }\n",
                "namespace App", "class A", "  constant K", "  field $x : ?int", "  method go(int $a) : string", "function f()",
                "enum E", "  member One");
        is("a.rb", "module M\n  class A\n    LIMIT = 3\n    def go(a)\n    end\n    def self.make\n    end\n  end\nend\n",
                "namespace M", "  class A", "    constant LIMIT", "    method go(a)", "    method make");
    }

    @Test
    public void cFamily() {
        is("a.c", "#define MAX 3\nstruct P { int x; char *n; };\nstatic int go(int a) { return a; }\nchar *name(void) { return 0; }\nenum E { A, B };\n",
                "constant MAX", "struct P", "  field x : int", "  field n : char", "function go(int a) : int", "function name(void) : char",
                "enum E", "  member A", "  member B");
        is("a.cpp", "namespace n {\nclass A {\npublic:\n  A(int x);\n  int go() const;\n  int f;\n};\nint A::go() const { return 1; }\n}\n",
                "namespace n", "  class A", "    method A(int x)", "    method go() : int", "    field f : int", "  function A::go() : int");
        is("a.cs", "namespace N;\npublic class A : B {\n  private int x;\n  public string Name { get; set; }\n  public A(int a) {}\n"
                + "  public Task<int> Go(string s) { return null; }\n}\npublic enum E { One }\n",
                "namespace N", "  class A", "    field x : int", "    property Name : string", "    constructor A(int a)",
                "    method Go(string s) : Task<int>", "  enum E", "    member One");
        is("a.m", "@interface A : NSObject\n- (void)go;\n@end\n@implementation A\n- (void)go {}\n@end\n",
                "class A", "  method go : (void)", "class A", "  method go : (void)");
    }

    @Test
    public void rustGoScalaKotlinLuaBash() {
        is("a.rs", "struct P { x: i32 }\nenum E { A, B(i32) }\ntrait T { fn go(&self); }\nimpl T for P { fn go(&self) {} }\nfn main() -> i32 { 1 }\n",
                "struct P", "  field x : i32", "enum E", "  member A", "  member B", "interface T", "  method go(&self)",
                "class T : P", "  method go(&self)", "function main() : i32");
        is("a.go", "package a\ntype P struct { X int }\ntype T interface { Go(a int) error }\nfunc (p *P) Run() {}\nfunc main() {}\nconst K = 1\n",
                "struct P", "  field X : int", "interface T", "  method Go(a int) : error", "method Run()", "function main()", "constant K");
        is("a.scala", "object A { val x = 1; def go(a: Int): Int = a }\ntrait T\nclass C(n: Int)\n",
                "class A", "  field x", "  method go(a: Int) : Int", "interface T", "class C(n: Int)");
        is("a.kt", "interface I\nenum class E { A }\nclass A(val n: Int) {\n  val x = 1\n  fun go(a: Int): String = \"\"\n}\nfun main() {}\n",
                "interface I", "enum E", "  member A", "class A", "  property x", "  method go(a: Int) : String", "function main()");
        is("a.lua", "function go(a) end\nlocal function f() end\nM.run = function(x) end\n",
                "function go(a)", "function f()", "function M.run(x)");
        is("a.sh", "NAME=x\ngo() { echo; }\nfunction run { echo; }\n", "variable NAME", "function go", "function run");
    }

    @Test
    public void dataAndMarkup() {
        is("a.json", "{\"a\": {\"b\": 1}, \"c\": [ {\"d\": 2} ]}", "key a", "  key b", "key c", "  key d");
        is("a.yml", "a:\n  b: 1\nc: [x]\n", "key a", "  key b", "key c");
        is("a.toml", "t = 1\n[server]\nport = 1\n", "key t", "key server", "  key port");
        is("a.tf", "resource \"aws\" \"web\" {\n  ami = \"x\"\n}\n", "class resource \"aws\" \"web\"", "  key ami");
        is("a.xml", "<a><b x=\"1\"/><c>t</c></a>", "element a", "  element b", "  element c");
        is("a.css", ".a, .b { color: red }\n@media print { p { margin: 0 } }\n@keyframes k { from { top: 0 } }\n",
                "rule .a, .b", "rule @media print", "  rule p", "rule k");
        is("a.scss", "$x: 1;\n@mixin go($a) { color: $a }\n.a { .b { top: 0 } }\n", "variable $x", "function go($a)", "rule .a", "  rule .b");
        is("a.md", "# One\ntext\n## Two\n# Three\n", "heading One", "  heading Two", "heading Three");
        is("Makefile", "X = 1\nall: a b\n\techo\n", "variable X", "function all");
    }

    /** The script and the style inside keep their place in the file. */
    @Test
    public void languagesInsideOthers() {
        String html = "<html><body id=\"main\"><p>x</p><script>function go(a) {}</script></body></html>";
        is("a.html", html, "element html", "  element body#main", "    element p", "    element script", "      function go(a)");
        List<Symbol> s = FileStructure.parse(html, "html");
        Symbol go = s.get(0).children.get(0).children.get(1).children.get(0);
        assertEquals(html.indexOf("go(a)"), go.offset);
        is("a.vue", "<template><div id=\"x\"/></template>\n<script lang=\"ts\">\nconst a: number = 1;\nfunction f(): void {}\n</script>\n",
                "element template", "  element div#x", "element script", "  variable a", "  function f() : void");
        is("a.svelte", "<script>let n = 1;</script>\n<p>x</p>\n", "element script", "  variable n", "element p");
    }

    /** Offsets count characters as the editor does, whatever their size in the file; broken code shows what is whole. */
    @Test
    public void offsetsAndErrors() {
        String source = "// \u00e4\u20ac\ud83d\ude00\nclass A {\n  void go() {}\n  void broken( {\n";
        List<Symbol> s = FileStructure.parse(source, "java");
        String all = Symbol.print(s, "");
        assertEquals(all, true, all.contains("go()"));
        for (Symbol top : s) {
            for (Symbol m : top.children) {
                if (m.name.equals("go")) {
                    assertEquals(source.indexOf("go()"), m.offset);
                }
            }
        }
    }

    /** Only with STRUCTURE_FILES="folder;folder": every file there with a grammar, several at once; the slowest are written. */
    @Test
    public void realFiles() throws Exception {
        String dirs = System.getenv("STRUCTURE_FILES");
        Assume.assumeTrue(dirs != null);
        java.util.Map<String, long[]> sums = new java.util.TreeMap<>();
        java.util.Map<java.nio.file.Path, Long> times = new java.util.concurrent.ConcurrentHashMap<>();
        java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newFixedThreadPool(8);
        for (String dir : dirs.split(";")) {
            try (java.util.stream.Stream<java.nio.file.Path> all = java.nio.file.Files.walk(java.nio.file.Path.of(dir))) {
                all.filter(f -> java.nio.file.Files.isRegularFile(f) && f.toFile().length() < 2_000_000
                        && Grammars.of(f.getFileName().toString()) != null).forEach(f -> pool.submit(() -> {
                            String text = new String(java.nio.file.Files.readAllBytes(f), java.nio.charset.StandardCharsets.UTF_8);
                            String g = Grammars.of(f.getFileName().toString());
                            long t = System.nanoTime();
                            List<Symbol> found = FileStructure.parse(text, g);
                            t = System.nanoTime() - t;
                            times.put(f, t);
                            synchronized (sums) {
                                long[] v = sums.computeIfAbsent(g, k -> new long[4]);
                                v[0]++;
                                v[1] += Symbol.print(found, "").lines().count();
                                v[2] += t / 1000;
                                v[3] += found.isEmpty() ? 1 : 0;
                            }
                            return null;
                        }));
            }
        }
        pool.shutdown();
        assertEquals(true, pool.awaitTermination(20, java.util.concurrent.TimeUnit.MINUTES));
        StringBuilder out = new StringBuilder();
        sums.forEach((g, v) -> out.append(String.format("%-11s %6d files %8d symbols %6d without, %7.2f ms each%n", g, v[0], v[1], v[3],
                v[2] / 1000.0 / v[0])));
        times.entrySet().stream().sorted((a, b) -> Long.compare(b.getValue(), a.getValue())).limit(8)
                .forEach(e -> out.append(e.getValue() / 1_000_000).append(" ms ").append(e.getKey()).append(System.lineSeparator()));
        java.nio.file.Files.writeString(java.nio.file.Path.of("build", "structure-files.txt"), out);
    }
}
