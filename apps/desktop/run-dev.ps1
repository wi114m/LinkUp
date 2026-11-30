# Запуск LinkUp з вихідного коду (для розробки)
$env:JAVA_HOME = 'C:\Program Files\Java\jdk-23'
& "$PSScriptRoot\mvnw.cmd" -q compile javafx:run
