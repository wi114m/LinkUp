// packer — збирає інсталятор LinkUp: стаб (LinkUpSetup-stub.exe) + tar.zst із папки + підпис.
//
//	go run . -stub setup.exe -root <папка з runtime\, app\LinkUp.jar, LinkUp.ico> -version 1.0.1 -out LinkUp-Setup-1.0.1.exe
package main

import (
	"archive/tar"
	"bytes"
	"encoding/binary"
	"encoding/json"
	"flag"
	"fmt"
	"io"
	"io/fs"
	"log"
	"os"
	"path/filepath"
	"runtime"

	"github.com/klauspost/compress/zstd"
)

func main() {
	stub := flag.String("stub", "", "стаб інсталятора (.exe)")
	root := flag.String("root", "", "папка з вмістом")
	version := flag.String("version", "", "версія LinkUp")
	out := flag.String("out", "", "вихідний .exe")
	flag.Parse()
	if *stub == "" || *root == "" || *version == "" || *out == "" {
		flag.Usage()
		os.Exit(2)
	}

	var total int64
	files := 0
	var list []string
	err := filepath.WalkDir(*root, func(p string, d fs.DirEntry, err error) error {
		if err != nil {
			return err
		}
		if d.Type().IsRegular() {
			info, _ := d.Info()
			total += info.Size()
			files++
			list = append(list, p)
		}
		return nil
	})
	if err != nil {
		log.Fatal(err)
	}

	stubBytes, err := os.ReadFile(*stub)
	if err != nil {
		log.Fatal(err)
	}
	f, err := os.Create(*out)
	if err != nil {
		log.Fatal(err)
	}
	defer f.Close()
	if _, err := f.Write(stubBytes); err != nil {
		log.Fatal(err)
	}

	cw := &countWriter{w: f}
	enc, err := zstd.NewWriter(cw, zstd.WithEncoderLevel(zstd.SpeedBestCompression),
		zstd.WithWindowSize(1<<25), zstd.WithEncoderConcurrency(runtime.NumCPU()))
	if err != nil {
		log.Fatal(err)
	}
	tw := tar.NewWriter(enc)
	man, _ := json.Marshal(map[string]any{"version": *version, "total": total, "files": files})
	_ = tw.WriteHeader(&tar.Header{Name: "payload.json", Mode: 0o644, Size: int64(len(man)), Typeflag: tar.TypeReg})
	_, _ = tw.Write(man)
	for _, p := range list {
		rel, _ := filepath.Rel(*root, p)
		info, _ := os.Stat(p)
		h := &tar.Header{Name: filepath.ToSlash(rel), Mode: 0o644, Size: info.Size(), ModTime: info.ModTime(), Typeflag: tar.TypeReg}
		if err := tw.WriteHeader(h); err != nil {
			log.Fatal(err)
		}
		in, err := os.Open(p)
		if err != nil {
			log.Fatal(err)
		}
		if _, err := io.Copy(tw, in); err != nil {
			log.Fatal(err)
		}
		in.Close()
	}
	if err := tw.Close(); err != nil {
		log.Fatal(err)
	}
	if err := enc.Close(); err != nil {
		log.Fatal(err)
	}

	var foot bytes.Buffer
	foot.WriteString("LUPAYLD1")
	_ = binary.Write(&foot, binary.LittleEndian, uint64(len(stubBytes)))
	_ = binary.Write(&foot, binary.LittleEndian, uint64(cw.n))
	_ = binary.Write(&foot, binary.LittleEndian, uint64(0))
	if _, err := f.Write(foot.Bytes()); err != nil {
		log.Fatal(err)
	}
	fmt.Printf("%s: %d файлів, %.1f МБ → архів %.1f МБ\n", *out, files, float64(total)/(1<<20), float64(cw.n)/(1<<20))
}

type countWriter struct {
	w io.Writer
	n int64
}

func (c *countWriter) Write(p []byte) (int, error) {
	n, err := c.w.Write(p)
	c.n += int64(n)
	return n, err
}
