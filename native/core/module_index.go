package core

import (
	"archive/zip"
	"bytes"
	"context"
	"crypto/sha256"
	"encoding/hex"
	"encoding/json"
	"errors"
	"fmt"
	"regexp"
	"strings"
	"sync"
	"time"
)

const (
	moduleIndexFormat  = 1
	moduleIndexBytes   = 1 << 20
	moduleFetchTimeout = 10 * time.Second
)

var (
	moduleIndexAddresses = []string{
		"https://raw.githubusercontent.com/guoapp-modules/index/main/index.json",
		"https://cdn.jsdelivr.net/gh/guoapp-modules/index@main/index.json",
		"https://fastly.jsdelivr.net/gh/guoapp-modules/index@main/index.json",
		"https://testingcf.jsdelivr.net/gh/guoapp-modules/index@main/index.json",
		"https://gh-proxy.org/https://raw.githubusercontent.com/guoapp-modules/index/main/index.json",
		"https://gh-proxy.com/https://raw.githubusercontent.com/guoapp-modules/index/main/index.json",
		"https://edgeone.gh-proxy.org/https://raw.githubusercontent.com/guoapp-modules/index/main/index.json",
		"https://ghfast.top/https://raw.githubusercontent.com/guoapp-modules/index/main/index.json",
	}
	moduleFileAddresses = []string{
		"https://raw.githubusercontent.com/%s/%s/%s",
		"https://cdn.jsdelivr.net/gh/%s@%s/%s",
		"https://fastly.jsdelivr.net/gh/%s@%s/%s",
		"https://testingcf.jsdelivr.net/gh/%s@%s/%s",
		"https://gh-proxy.org/https://raw.githubusercontent.com/%s/%s/%s",
		"https://gh-proxy.com/https://raw.githubusercontent.com/%s/%s/%s",
		"https://edgeone.gh-proxy.org/https://raw.githubusercontent.com/%s/%s/%s",
		"https://ghfast.top/https://raw.githubusercontent.com/%s/%s/%s",
	}
	moduleIndexRepo = regexp.MustCompile(`^[A-Za-z0-9-]+/[A-Za-z0-9._-]+$`)
	moduleIndexTag  = regexp.MustCompile(`^v\d+\.\d+\.\d+$`)
	moduleIndexHash = regexp.MustCompile(`^[0-9a-f]{64}$`)
)

type moduleIndexEntry struct {
	ID          string            `json:"id"`
	Name        string            `json:"name"`
	Version     string            `json:"version"`
	Description string            `json:"description"`
	API         int               `json:"api"`
	Adult       bool              `json:"adult"`
	Repo        string            `json:"repo"`
	Tag         string            `json:"tag"`
	SHA256      map[string]string `json:"sha256"`
	Bundled     bool              `json:"bundled,omitempty"`
}

func (entry moduleIndexEntry) usable() bool {
	return entry.API == moduleAPIVersion && moduleIDPattern.MatchString(entry.ID) && strings.TrimSpace(entry.Name) != "" &&
		moduleIndexRepo.MatchString(entry.Repo) && moduleIndexTag.MatchString(entry.Tag) &&
		moduleIndexHash.MatchString(entry.SHA256[moduleManifest]) && moduleIndexHash.MatchString(entry.SHA256[moduleEntry])
}

func parseModuleIndex(raw []byte) ([]moduleIndexEntry, error) {
	var index struct {
		Format  int                `json:"format"`
		Modules []moduleIndexEntry `json:"modules"`
	}
	if err := json.Unmarshal(raw, &index); err != nil {
		return nil, errors.New("索引格式无效")
	}
	if index.Format != moduleIndexFormat {
		return nil, fmt.Errorf("索引格式为第 %d 版，请更新应用", index.Format)
	}
	entries := []moduleIndexEntry{}
	for _, entry := range index.Modules {
		if entry.usable() {
			entries = append(entries, entry)
		}
	}
	return entries, nil
}

// moduleIndexVoteIndexes 一致性投票使用的相互独立源下标：
// raw.githubusercontent / jsdelivr / gh-proxy.org / ghfast.top
var moduleIndexVoteIndexes = []int{0, 1, 4, 7}

type moduleIndexVote struct {
	mirror int
	raw    []byte
}

func (engine *nativeEngine) fetchModuleIndexVotes(ctx context.Context) []moduleIndexVote {
	var (
		mu    sync.Mutex
		wg    sync.WaitGroup
		votes []moduleIndexVote
	)
	for _, index := range moduleIndexVoteIndexes {
		if index >= len(moduleIndexAddresses) {
			continue
		}
		wg.Add(1)
		go func(mirror int, address string) {
			defer wg.Done()
			raw, err := engine.fetchModuleResource(ctx, address, moduleIndexBytes)
			if err != nil {
				return
			}
			mu.Lock()
			votes = append(votes, moduleIndexVote{mirror: mirror, raw: raw})
			mu.Unlock()
		}(index, moduleIndexAddresses[index])
	}
	wg.Wait()
	return votes
}

func (engine *nativeEngine) moduleIndex(ctx context.Context) ([]moduleIndexEntry, int, error) {
	votes := engine.fetchModuleIndexVotes(ctx)
	if ctx.Err() != nil {
		return nil, 0, ctx.Err()
	}
	type moduleIndexGroup struct {
		entries []moduleIndexEntry
		mirror  int
		count   int
		key     []byte
	}
	var groups []moduleIndexGroup
	for _, vote := range votes {
		entries, err := parseModuleIndex(vote.raw)
		if err != nil {
			continue
		}
		key, err := json.Marshal(entries)
		if err != nil {
			continue
		}
		placed := false
		for i := range groups {
			if bytes.Equal(groups[i].key, key) {
				groups[i].count++
				placed = true
				break
			}
		}
		if !placed {
			groups = append(groups, moduleIndexGroup{entries: entries, mirror: vote.mirror, count: 1, key: key})
		}
	}
	best := -1
	for i := range groups {
		if best < 0 || groups[i].count > groups[best].count {
			best = i
		}
	}
	// 单一独立源可达：沿用旧行为，但记录诊断
	if best >= 0 && len(votes) == 1 {
		engine.recordModuleIndexDiagnostic("warn", "仅单一独立源可达，索引未交叉验证")
		return groups[best].entries, groups[best].mirror, nil
	}
	// 严格多数一致：采用共识结果
	if best >= 0 && groups[best].count*2 > len(votes) {
		return groups[best].entries, groups[best].mirror, nil
	}
	if best < 0 {
		// 投票源全部不可达或解析失败：回退逐源顺序尝试（与旧行为一致）
		var failures []string
		for mirror, address := range moduleIndexAddresses {
			raw, err := engine.fetchModuleResource(ctx, address, moduleIndexBytes)
			if err == nil {
				var entries []moduleIndexEntry
				if entries, err = parseModuleIndex(raw); err == nil {
					return entries, mirror, nil
				}
			}
			failures = append(failures, err.Error())
		}
		return nil, 0, fmt.Errorf("读取模块索引失败：%s", strings.Join(failures, "；"))
	}
	// 多个源可解析但互不一致：疑似镜像投毒，拒绝使用
	engine.recordModuleIndexDiagnostic("error", fmt.Sprintf("模块索引在 %d 个源之间不一致，疑似篡改，已拒绝", len(votes)))
	return nil, 0, errors.New("模块索引在多个源之间不一致，疑似被篡改，请稍后重试")
}

func (engine *nativeEngine) recordModuleIndexDiagnostic(level, message string) {
	if engine.downloader == nil {
		return
	}
	engine.downloader.recordDiagnostic(diagnosticEvent{
		Time:    time.Now(),
		Level:   level,
		Event:   "module_index",
		Message: message,
	})
}

func (engine *nativeEngine) moduleStore(ctx context.Context) (map[string]any, error) {
	entries, _, err := engine.moduleIndex(ctx)
	bundled := bundledIndexEntries()
	if err != nil && len(bundled) == 0 {
		return nil, err
	}
	items := append(bundled, entries...)
	result := map[string]any{"items": items}
	if err != nil {
		result["warning"] = err.Error()
	}
	return result, nil
}

func (engine *nativeEngine) indexedModulePackage(ctx context.Context, id string, bundled bool) ([]byte, error) {
	if bundled {
		modules, _ := readBundledModules()
		if modules[id].raw == nil {
			return nil, fmt.Errorf("安装包没有内置 %s", id)
		}
		return zipModuleFiles(modules[id].raw, modules[id].code)
	}
	entries, mirror, err := engine.moduleIndex(ctx)
	if err != nil {
		return nil, err
	}
	for _, entry := range entries {
		if entry.ID != id {
			continue
		}
		manifest, err := engine.fetchIndexedFile(ctx, entry, mirror, moduleManifest, moduleManifestBytes)
		if err != nil {
			return nil, err
		}
		code, err := engine.fetchIndexedFile(ctx, entry, mirror, moduleEntry, moduleEntryBytes)
		if err != nil {
			return nil, err
		}
		return zipModuleFiles(manifest, code)
	}
	return nil, fmt.Errorf("模块索引里没有 %s", id)
}

func (engine *nativeEngine) fetchIndexedFile(ctx context.Context, entry moduleIndexEntry, mirror int, name string, limit int) ([]byte, error) {
	var failures []string
	for offset := range moduleFileAddresses {
		pattern := moduleFileAddresses[(mirror+offset)%len(moduleFileAddresses)]
		data, err := engine.fetchModuleResource(ctx, fmt.Sprintf(pattern, entry.Repo, entry.Tag, name), limit)
		if err == nil {
			sum := sha256.Sum256(data)
			if hex.EncodeToString(sum[:]) == entry.SHA256[name] {
				return data, nil
			}
			err = errors.New("文件校验不符")
		}
		failures = append(failures, err.Error())
	}
	return nil, fmt.Errorf("下载 %s 的 %s 失败：%s", entry.Name, name, strings.Join(failures, "；"))
}

func (engine *nativeEngine) fetchModuleResource(ctx context.Context, address string, limit int) ([]byte, error) {
	ctx, cancel := context.WithTimeout(ctx, moduleFetchTimeout)
	defer cancel()
	return engine.fetchLimited(ctx, address, limit)
}

func zipModuleFiles(manifest, code []byte) ([]byte, error) {
	var buffer bytes.Buffer
	archive := zip.NewWriter(&buffer)
	for _, file := range []struct {
		name string
		data []byte
	}{{moduleManifest, manifest}, {moduleEntry, code}} {
		writer, err := archive.Create(file.name)
		if err != nil {
			return nil, err
		}
		if _, err := writer.Write(file.data); err != nil {
			return nil, err
		}
	}
	if err := archive.Close(); err != nil {
		return nil, err
	}
	return buffer.Bytes(), nil
}
