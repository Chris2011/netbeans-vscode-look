; What the explorer shows of a file. @<kind>: the whole definition, see SymbolKind; @name, @params, @returns, @id: its label.
(module name: (_) @name) @namespace
(class name: (_) @name) @class
(method name: (_) @name parameters: (_)? @params) @method
(singleton_method name: (_) @name parameters: (_)? @params) @method
(assignment left: (constant) @name) @constant
